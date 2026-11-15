package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListClassSessionEntriesHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val entryRepository: EntryRepository,
    private val taggedEntries: TaggedEntries,
    private val currentOwner: CurrentOwner,
) : ListClassSessionEntriesUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListClassSessionEntriesQuery): ClassSessionEntries {
        val ownerId = this.currentOwner.get()
        val classSessionId = ClassSessionId(query.classSessionId)
        this.classSessionRepository.findById(ownerId, classSessionId)
            ?: throw FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)
        val entries = this.entryRepository.findByClassSession(ownerId, classSessionId)
        return ClassSessionEntries(this.taggedEntries.of(ownerId, entries), EntryCounts.of(entries))
    }
}
