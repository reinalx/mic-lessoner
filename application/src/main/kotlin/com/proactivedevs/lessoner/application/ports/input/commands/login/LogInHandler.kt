package com.proactivedevs.lessoner.application.ports.input.commands.login

import com.proactivedevs.lessoner.application.ports.output.auth.AuthSession
import com.proactivedevs.lessoner.application.ports.output.auth.CredentialsVerifier
import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant

@Service
class LogInHandler(
    private val loginAttemptsRepository: LoginAttemptsRepository,
    private val credentialsVerifier: CredentialsVerifier,
    private val authSession: AuthSession,
    private val clock: Clock,
) : LogInUseCase {
    @Transactional(noRollbackFor = [FunctionalException::class])
    override fun execute(command: LogInCommand) {
        val username = Username.ofOrNull(command.username) ?: throw FunctionalException(ErrorCode.INVALID_CREDENTIALS)
        val now = this.clock.instant()
        val attempts = this.loginAttemptsRepository.lockFor(username)
        if (attempts.isLocked(now)) throw lockedException(attempts, now)

        val ownerId =
            this.credentialsVerifier.verify(username, command.password) ?: failLogin(attempts, now)
        this.loginAttemptsRepository.save(attempts.registerSuccess())
        this.authSession.start(ownerId)
    }

    private fun failLogin(
        attempts: LoginAttempts,
        now: Instant,
    ): Nothing {
        val failed = attempts.registerFailure(now)
        this.loginAttemptsRepository.save(failed)
        if (failed.isLocked(now)) {
            log.warn("Login locked after {} failed attempts", failed.failedAttempts)
            throw lockedException(failed, now)
        }
        log.warn("Login failed ({} of {} attempts)", failed.failedAttempts, LoginAttempts.MAX_FAILED_ATTEMPTS)
        throw FunctionalException(ErrorCode.INVALID_CREDENTIALS)
    }

    private fun lockedException(
        attempts: LoginAttempts,
        now: Instant,
    ) = FunctionalException(
        ErrorCode.LOGIN_LOCKED,
        mapOf(RETRY_AFTER_SECONDS to attempts.retryAfterSeconds(now)),
    )

    companion object {
        private const val RETRY_AFTER_SECONDS = "retryAfterSeconds"

        private val log = LoggerFactory.getLogger(LogInHandler::class.java)
    }
}
