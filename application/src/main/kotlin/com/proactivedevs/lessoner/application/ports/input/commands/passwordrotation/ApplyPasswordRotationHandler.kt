package com.proactivedevs.lessoner.application.ports.input.commands.passwordrotation

import com.proactivedevs.lessoner.application.ports.output.auth.PasswordFingerprintRepository
import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ApplyPasswordRotationHandler(
    private val passwordFingerprintRepository: PasswordFingerprintRepository,
    private val sessionStore: SessionStore,
) : ApplyPasswordRotationUseCase {
    @Transactional
    override fun execute(command: ApplyPasswordRotationCommand) {
        val stored = this.passwordFingerprintRepository.find(command.ownerId)
        if (stored == command.fingerprint) return

        val closedSessions = this.sessionStore.closeAll()
        this.passwordFingerprintRepository.save(command.ownerId, command.fingerprint)
        log.info("Password rotation applied: {} sessions closed", closedSessions)
    }

    companion object {
        private val log = LoggerFactory.getLogger(ApplyPasswordRotationHandler::class.java)
    }
}
