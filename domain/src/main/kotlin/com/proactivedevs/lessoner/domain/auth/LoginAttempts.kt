package com.proactivedevs.lessoner.domain.auth

import java.time.Duration
import java.time.Instant

data class LoginAttempts(
    val username: Username,
    val failedAttempts: Int = 0,
    val lockedUntil: Instant? = null,
) {
    fun isLocked(now: Instant): Boolean = this.lockedUntil?.isAfter(now) == true

    fun retryAfterSeconds(now: Instant): Long {
        val remaining = Duration.between(now, requireNotNull(this.lockedUntil))
        return Math.ceilDiv(remaining.toNanos(), NANOS_PER_SECOND)
    }

    fun registerFailure(now: Instant): LoginAttempts =
        when {
            isLocked(now) -> this
            this.lockedUntil != null -> LoginAttempts(this.username).registerFailure(now)
            else -> countFailure(now)
        }

    fun registerSuccess(): LoginAttempts = LoginAttempts(this.username)

    private fun countFailure(now: Instant): LoginAttempts {
        val failures = this.failedAttempts + 1
        return copy(
            failedAttempts = failures,
            lockedUntil = if (failures >= MAX_FAILED_ATTEMPTS) now.plus(LOCK_DURATION) else null,
        )
    }

    companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        val LOCK_DURATION: Duration = Duration.ofMinutes(15)

        private const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
