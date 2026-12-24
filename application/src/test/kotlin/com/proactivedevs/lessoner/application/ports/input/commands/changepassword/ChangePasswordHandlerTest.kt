package com.proactivedevs.lessoner.application.ports.input.commands.changepassword

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import com.proactivedevs.lessoner.application.ports.output.user.PasswordHasher
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.user.NewPassword
import com.proactivedevs.lessoner.domain.user.PasswordHash
import com.proactivedevs.lessoner.domain.user.User
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ChangePasswordHandlerTest {
    private val userRepository = mockk<UserRepository>(relaxed = true)
    private val loginAttemptsRepository = mockk<LoginAttemptsRepository>(relaxed = true)
    private val sessionStore = mockk<SessionStore>(relaxed = true)
    private val passwordHasher = mockk<PasswordHasher>()
    private val handler =
        ChangePasswordHandler(this.userRepository, this.passwordHasher, this.loginAttemptsRepository, this.sessionStore)

    private val user = Instancio.create(User::class.java)
    private val attempts = LoginAttempts(this.user.username, failedAttempts = 4)

    @BeforeEach
    fun stubs() {
        every { loginAttemptsRepository.lockFor(user.username) } returns attempts
        every { userRepository.find(user.username) } returns user
    }

    @Test
    fun givenUser_whenExecute_thenLocksThenSavesTheHashClearsAttemptsAndClosesOnlyItsSessions() {
        val hash = Instancio.create(PasswordHash::class.java)
        every { passwordHasher.hash(NewPassword.of("secret-password")) } returns hash

        this.handler.execute(ChangePasswordCommand(this.user.username.value, "secret-password"))

        verifyOrder {
            loginAttemptsRepository.lockFor(user.username)
            userRepository.find(user.username)
            userRepository.save(user.changePassword(hash))
        }
        verify { loginAttemptsRepository.save(LoginAttempts(user.username)) }
        verify { sessionStore.closeAllOf(user.ownerId) }
    }

    @Test
    fun givenUnknownUser_whenExecute_thenFails() {
        every { userRepository.find(user.username) } returns null

        assertThatThrownBy { handler.execute(ChangePasswordCommand(user.username.value, "secret-password")) }
            .extracting("code")
            .isEqualTo(ErrorCode.USER_NOT_FOUND.code)
        verify(exactly = 0) { userRepository.save(any()) }
    }
}
