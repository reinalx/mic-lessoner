package com.proactivedevs.lessoner.domain.auth

import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class LoginAttemptsTest {
    private val username = Instancio.create(Username::class.java)
    private val now = Instant.parse("2026-10-13T10:00:00Z")

    @Test
    fun givenFourFailures_whenFifthFails_thenIsLockedForFifteenMinutes() {
        // Given
        val fourFailures = failTimes(LoginAttempts.MAX_FAILED_ATTEMPTS - 1)

        // When
        val attempts = fourFailures.registerFailure(this.now)

        // Then
        assertThat(attempts.isLocked(this.now)).isTrue()
        assertThat(attempts.lockedUntil).isEqualTo(this.now.plus(Duration.ofMinutes(15)))
        assertThat(attempts.retryAfterSeconds(this.now)).isEqualTo(900)
    }

    @Test
    fun givenLessThanMaxFailures_whenFail_thenIsNotLocked() {
        // When
        val attempts = failTimes(LoginAttempts.MAX_FAILED_ATTEMPTS - 1)

        // Then
        assertThat(attempts.failedAttempts).isEqualTo(LoginAttempts.MAX_FAILED_ATTEMPTS - 1)
        assertThat(attempts.isLocked(this.now)).isFalse()
    }

    @Test
    fun givenPartialSeconds_whenRetryAfterSeconds_thenRoundsUp() {
        // Given
        val locked = failTimes(LoginAttempts.MAX_FAILED_ATTEMPTS)

        // When
        val seconds = locked.retryAfterSeconds(this.now.plusMillis(1500))

        // Then
        assertThat(seconds).isEqualTo(899)
    }

    @Test
    fun givenLocked_whenFail_thenLockIsNotExtended() {
        // Given
        val locked = failTimes(LoginAttempts.MAX_FAILED_ATTEMPTS)
        val later = this.now.plusSeconds(60)

        // When
        val attempts = locked.registerFailure(later)

        // Then
        assertThat(attempts).isEqualTo(locked)
    }

    @Test
    fun givenFailures_whenSuccess_thenCounterStartsOver() {
        // Given
        val failed = failTimes(LoginAttempts.MAX_FAILED_ATTEMPTS - 1)

        // When
        val attempts = failed.registerSuccess()

        // Then
        assertThat(attempts).isEqualTo(LoginAttempts(this.username))
    }

    @Test
    fun givenLockHasExpired_whenFail_thenStartsANewSeries() {
        // Given
        val locked = failTimes(LoginAttempts.MAX_FAILED_ATTEMPTS)
        val afterLock = this.now.plus(LoginAttempts.LOCK_DURATION)

        // When
        val attempts = locked.registerFailure(afterLock)

        // Then
        assertThat(locked.isLocked(afterLock)).isFalse()
        assertThat(attempts.failedAttempts).isEqualTo(1)
        assertThat(attempts.lockedUntil).isNull()
    }

    private fun failTimes(times: Int): LoginAttempts =
        (1..times).fold(LoginAttempts(this.username)) { attempts, _ -> attempts.registerFailure(this.now) }
}
