package com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class UpdateClassSessionHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
) : UpdateClassSessionUseCase {
    @Transactional
    override fun execute(command: UpdateClassSessionCommand): ClassSession {
        val session =
            this.classSessionRepository.findById(this.currentOwner.get(), ClassSessionId(command.id))
                ?: throw FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)
        val described =
            session.describe(ClassSessionTitle.ofOrNull(command.title), ClassSessionNote.ofOrNull(command.note))
        this.classSessionRepository.save(described)
        return described
    }
}
