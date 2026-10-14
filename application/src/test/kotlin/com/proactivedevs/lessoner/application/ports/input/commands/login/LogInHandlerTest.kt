package com.proactivedevs.lessoner.application.ports.input.commands.login

import com.proactivedevs.lessoner.application.ports.output.auth.AuthSession
import com.proactivedevs.lessoner.application.ports.output.auth.CredentialsVerifier
import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class LogInHandlerTest {
    private val loginAttemptsRepository = mockk<LoginAttemptsRepository>()
    private val credentialsVerifier = mockk<CredentialsVerifier>()
    private val authSession = mockk<AuthSession>()
    private val now = Instant.parse("2026-10-13T10:00:00Z")
    private val handler =
        LogInHandler(
            this.loginAttemptsRepository,
            this.credentialsVerifier,
            this.authSession,
            Clock.fixed(this.now, ZoneOffset.UTC),
        )
    private val username = Username.of("lessoner")
    private val command = LogInCommand("  Lessoner ", "secret")

    @Test
    fun givenLockedUsername_whenExecute_thenFailsWithoutCheckingCredentials() {
        // Given
        val locked = lockedAttempts()
        every { loginAttemptsRepository.lockFor(username) } returns locked

        // When / Then
        assertThatThrownBy { this.handler.execute(this.command) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.LOGIN_LOCKED.code)
                assertThat(it.details).containsEntry("retryAfterSeconds", 900L)
            }
        verify(exactly = 0) { credentialsVerifier.verify(any(), any()) }
        verify(exactly = 0) { loginAttemptsRepository.save(any()) }
    }

    @Test
    fun givenWrongCredentials_whenExecute_thenSavesTheFailureAndFailsWithInvalidCredentials() {
        // Given
        every { loginAttemptsRepository.lockFor(username) } returns
            LoginAttempts(this.username)
        every { credentialsVerifier.verify(username, "secret") } returns
            null
        val saved = slot<LoginAttempts>()
        every { loginAttemptsRepository.save(capture(saved)) } just Runs

        // When / Then
        assertThatThrownBy { this.handler.execute(this.command) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.INVALID_CREDENTIALS.code)
            }
        assertThat(saved.captured.failedAttempts).isEqualTo(1)
        verify(exactly = 0) { authSession.start(any()) }
    }

    @Test
    fun givenFourFailures_whenFifthFails_thenFailsWithLoginLockedAndRetryAfterSeconds() {
        // Given
        val fourFailures = LoginAttempts(this.username, failedAttempts = LoginAttempts.MAX_FAILED_ATTEMPTS - 1)
        every { loginAttemptsRepository.lockFor(username) } returns
            fourFailures
        every { credentialsVerifier.verify(any(), any()) } returns null
        val saved = slot<LoginAttempts>()
        every { loginAttemptsRepository.save(capture(saved)) } just Runs

        // When / Then
        assertThatThrownBy { this.handler.execute(this.command) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.LOGIN_LOCKED.code)
                assertThat(it.details).containsEntry("retryAfterSeconds", 900L)
            }
        assertThat(saved.captured.isLocked(this.now)).isTrue()
    }

    @Test
    fun givenRightCredentials_whenExecute_thenResetsTheCounterAndStartsTheSession() {
        // Given
        val ownerId = Instancio.create(OwnerId::class.java)
        every { loginAttemptsRepository.lockFor(username) } returns
            LoginAttempts(this.username, failedAttempts = 3)
        every { credentialsVerifier.verify(username, "secret") } returns
            ownerId
        every { loginAttemptsRepository.save(any()) } just Runs
        every { authSession.start(ownerId) } just Runs

        // When
        this.handler.execute(this.command)

        // Then
        verify { loginAttemptsRepository.save(LoginAttempts(username)) }
        verify { authSession.start(ownerId) }
    }

    @Test
    fun givenLockThatHasExpired_whenRightCredentials_thenStartsTheSession() {
        // Given
        val ownerId = Instancio.create(OwnerId::class.java)
        val expired = LoginAttempts(this.username, MAX, this.now.minusSeconds(1))
        every { loginAttemptsRepository.lockFor(username) } returns expired
        every { credentialsVerifier.verify(any(), any()) } returns ownerId
        every { loginAttemptsRepository.save(any()) } just Runs
        every { authSession.start(ownerId) } just Runs

        // When
        this.handler.execute(this.command)

        // Then
        verify { authSession.start(ownerId) }
    }

    @Test
    fun givenBlankUsername_whenExecute_thenFailsWithInvalidCredentialsWithoutTouchingAttempts() {
        // When / Then
        assertThatThrownBy { this.handler.execute(LogInCommand("   ", "secret")) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.INVALID_CREDENTIALS.code)
            }
        verify(exactly = 0) { loginAttemptsRepository.lockFor(any()) }
    }

    @Test
    fun givenCommand_whenToString_thenDoesNotExposeThePassword() {
        // When / Then
        assertThat(this.command.toString()).doesNotContain("secret")
    }

    private fun lockedAttempts() =
        LoginAttempts(this.username, MAX, this.now.plusSeconds(LoginAttempts.LOCK_DURATION.seconds))

    private companion object {
        const val MAX = LoginAttempts.MAX_FAILED_ATTEMPTS
    }
}
