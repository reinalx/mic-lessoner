package com.proactivedevs.lessoner.application.ports.input.queries.getentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.readmodels.entry.EntryDetail
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class GetEntryHandler(
    private val entryRepository: EntryRepository,
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val taggedEntries: TaggedEntries,
    private val practiceRepository: PracticeRepository,
) : GetEntryUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetEntryQuery): EntryDetail {
        val ownerId = this.currentOwner.get()
        val entry =
            this.entryRepository.findById(ownerId, EntryId(query.entryId))
                ?: throw FunctionalException(ErrorCode.ENTRY_NOT_FOUND)
        val classSession = entry.classSessionId?.let { this.classSessionRepository.findById(ownerId, it) }
        val review = this.practiceRepository.findReviewItem(ownerId, entry.id)?.memory
        return EntryDetail(this.taggedEntries.of(ownerId, entry), classSession, review)
    }
}
