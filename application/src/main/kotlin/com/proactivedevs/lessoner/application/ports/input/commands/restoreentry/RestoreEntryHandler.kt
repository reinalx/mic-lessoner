package com.proactivedevs.lessoner.application.ports.input.commands.restoreentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class RestoreEntryHandler(
    private val entryRepository: EntryRepository,
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val taggedEntries: TaggedEntries,
) : RestoreEntryUseCase {
    @Transactional
    override fun execute(command: RestoreEntryCommand): TaggedEntry {
        val ownerId = this.currentOwner.get()
        val id = EntryId(command.entryId)
        this.classSessionRepository.lockOwner(ownerId)
        if (!this.entryRepository.restore(ownerId, id)) throw FunctionalException(ErrorCode.ENTRY_NOT_FOUND)
        val entry = checkNotNull(this.entryRepository.findForUpdate(ownerId, id))
        return this.taggedEntries.of(ownerId, entry)
    }
}
