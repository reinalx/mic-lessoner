package com.proactivedevs.lessoner.application.ports.input.commands.createuser

import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogCommand
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogUseCase
import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.user.PasswordHasher
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.user.NewPassword
import com.proactivedevs.lessoner.domain.user.PasswordHash
import com.proactivedevs.lessoner.domain.user.User
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class CreateUserHandlerTest {
    private val userRepository = mockk<UserRepository>(relaxed = true)
    private val passwordHasher = mockk<PasswordHasher>()
    private val loginAttemptsRepository = mockk<LoginAttemptsRepository>(relaxed = true)
    private val seedUseCase = mockk<SeedInitialTagCatalogUseCase>(relaxed = true)
    private val handler =
        CreateUserHandler(this.userRepository, this.passwordHasher, this.loginAttemptsRepository, this.seedUseCase)

    private val username = Instancio.create(Username::class.java)
    private val hash = Instancio.create(PasswordHash::class.java)

    @BeforeEach
    fun stubs() {
        every { passwordHasher.hash(NewPassword.of(PASSWORD)) } returns hash
        every { loginAttemptsRepository.lockFor(username) } returns LoginAttempts(username, failedAttempts = 3)
    }

    @Test
    fun givenNewName_whenExecute_thenAddsAnActiveUserWithCatalogAndNoFailedAttempts() {
        val added = slot<User>()
        every { userRepository.add(capture(added)) } just runs

        this.handler.execute(CreateUserCommand("  ${this.username.value.uppercase()} ", PASSWORD))

        assertThat(added.captured.username).isEqualTo(this.username)
        assertThat(added.captured.passwordHash).isEqualTo(this.hash)
        assertThat(added.captured.active).isTrue()
        verify { loginAttemptsRepository.save(LoginAttempts(username)) }
        verify { seedUseCase.execute(SeedInitialTagCatalogCommand(added.captured.ownerId.value)) }
    }

    @Test
    fun givenNameInUse_whenExecute_thenFailsWithoutSeedingTheCatalog() {
        every { userRepository.add(any()) } throws FunctionalException(ErrorCode.USERNAME_IN_USE)

        assertThatThrownBy { handler.execute(CreateUserCommand(username.value, PASSWORD)) }
            .extracting("code")
            .isEqualTo(ErrorCode.USERNAME_IN_USE.code)
        verify(exactly = 0) { seedUseCase.execute(any()) }
    }

    @Test
    fun givenShortPassword_whenExecute_thenAddsNothing() {
        assertThatThrownBy { handler.execute(CreateUserCommand(username.value, "short")) }
            .extracting("code")
            .isEqualTo(ErrorCode.INVALID_NEW_PASSWORD.code)
        verify(exactly = 0) { userRepository.add(any()) }
    }

    @Test
    fun givenCommand_whenToString_thenDoesNotExposeThePassword() {
        assertThat(CreateUserCommand("ana", PASSWORD).toString()).doesNotContain(PASSWORD)
    }

    private companion object {
        const val PASSWORD = "secret-password"
    }
}
