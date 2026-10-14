package com.proactivedevs.lessoner.application.ports.input.commands.startclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class StartClassSessionHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : StartClassSessionUseCase {
    @Transactional
    override fun execute(command: StartClassSessionCommand): ClassSession {
        val ownerId = this.currentOwner.get()
        val now = this.clock.instant()
        this.classSessionRepository.lockOwner(ownerId)
        val active = this.classSessionRepository.findActive(ownerId)
        if (command.finishActive) active?.let { this.classSessionRepository.save(it.finish(now)) }
        val started =
            ClassSession.start(
                ownerId,
                ClassSessionTitle.ofOrNull(command.title),
                ClassSessionNote.ofOrNull(command.note),
                now,
                active.takeUnless { command.finishActive },
            )
        this.classSessionRepository.save(started)
        return started
    }
}
