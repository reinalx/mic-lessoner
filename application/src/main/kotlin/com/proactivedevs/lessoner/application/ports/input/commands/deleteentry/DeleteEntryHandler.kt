package com.proactivedevs.lessoner.application.ports.input.commands.deleteentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.practice.PracticeInvalidation
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class DeleteEntryHandler(
    private val entryRepository: EntryRepository,
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val practiceInvalidation: PracticeInvalidation,
    private val clock: Clock,
) : DeleteEntryUseCase {
    @Transactional
    override fun execute(command: DeleteEntryCommand) {
        val ownerId = this.currentOwner.get()
        val id = EntryId(command.entryId)
        this.classSessionRepository.lockOwner(ownerId)
        this.practiceInvalidation.lock(ownerId)
        if (!this.entryRepository.markDeleted(ownerId, id, this.clock.instant())) {
            throw FunctionalException(ErrorCode.ENTRY_NOT_FOUND)
        }
        this.entryRepository.purgeDeletedExcept(ownerId, id)
        this.practiceInvalidation.skip(ownerId, id)
    }
}
