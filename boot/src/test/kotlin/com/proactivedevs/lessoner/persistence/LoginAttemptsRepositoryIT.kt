package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.auth.Username
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

@IntegrationTest
class LoginAttemptsRepositoryIT {
    @Autowired
    private lateinit var repository: LoginAttemptsRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val username = Username.of("it-${UUID.randomUUID()}")

    @Test
    fun givenUnknownUsername_whenLockFor_thenCreatesTheRowWithoutFailures() {
        // When
        val attempts = this.transactionTemplate.execute { this.repository.lockFor(this.username) }

        // Then
        assertThat(attempts).isEqualTo(LoginAttempts(this.username))
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun givenSavedAttempts_whenLockFor_thenReturnsCounterAndLock() {
        // Given
        val lockedUntil = Instant.parse("2026-10-13T10:15:00Z")
        val saved = LoginAttempts(this.username, LoginAttempts.MAX_FAILED_ATTEMPTS, lockedUntil)
        this.transactionTemplate.executeWithoutResult {
            this.repository.lockFor(this.username)
            this.repository.save(saved)
        }

        // When
        val attempts = this.transactionTemplate.execute { this.repository.lockFor(this.username) }

        // Then
        assertThat(attempts).isEqualTo(saved)
        assertThat(countRows()).isEqualTo(1)
    }

    private fun countRows(): Int? =
        this.jdbcTemplate.queryForObject(
            "select count(*) from lessoner.login_attempt where username = ?",
            Int::class.java,
            this.username.value,
        )
}
