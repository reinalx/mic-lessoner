package com.proactivedevs.lessoner.application.ports.input.commands.finishclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class FinishClassSessionHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : FinishClassSessionUseCase {
    @Transactional
    override fun execute(command: FinishClassSessionCommand): ClassSession {
        val ownerId = this.currentOwner.get()
        this.classSessionRepository.lockOwner(ownerId)
        val session =
            this.classSessionRepository.findById(ownerId, ClassSessionId(command.id))
                ?: throw FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)
        val finished = session.finish(this.clock.instant())
        this.classSessionRepository.save(finished)
        return finished
    }
}
