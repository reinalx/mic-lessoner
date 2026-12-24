package com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.user.User
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DeactivateUserHandlerTest {
    private val userRepository = mockk<UserRepository>(relaxed = true)
    private val loginAttemptsRepository = mockk<LoginAttemptsRepository>(relaxed = true)
    private val sessionStore = mockk<SessionStore>(relaxed = true)
    private val handler = DeactivateUserHandler(this.userRepository, this.loginAttemptsRepository, this.sessionStore)

    private val user = Instancio.create(User::class.java)
    private val attempts = LoginAttempts(this.user.username, failedAttempts = 4)

    @BeforeEach
    fun stubs() {
        every { loginAttemptsRepository.lockFor(user.username) } returns attempts
        every { userRepository.find(user.username) } returns user
    }

    @Test
    fun givenUser_whenExecuteTwice_thenDeactivatesAndClosesItsSessionsWithoutFailing() {
        every { userRepository.find(user.username) } returnsMany listOf(user, user.deactivate())

        repeat(2) { this.handler.execute(DeactivateUserCommand(this.user.username.value)) }

        verify(exactly = 2) { userRepository.save(user.deactivate()) }
        verify(exactly = 2) { sessionStore.closeAllOf(user.ownerId) }
        verifyOrder {
            loginAttemptsRepository.lockFor(user.username)
            userRepository.find(user.username)
        }
    }

    @Test
    fun givenUnknownUser_whenExecute_thenFails() {
        every { userRepository.find(user.username) } returns null

        assertThatThrownBy { handler.execute(DeactivateUserCommand(user.username.value)) }
            .extracting("code")
            .isEqualTo(ErrorCode.USER_NOT_FOUND.code)
        verify(exactly = 0) { userRepository.save(any()) }
    }
}
