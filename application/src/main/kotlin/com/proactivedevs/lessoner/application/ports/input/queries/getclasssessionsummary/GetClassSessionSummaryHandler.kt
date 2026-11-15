package com.proactivedevs.lessoner.application.ports.input.queries.getclasssessionsummary

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionSummary
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class GetClassSessionSummaryHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val entryRepository: EntryRepository,
    private val taggedEntries: TaggedEntries,
    private val currentOwner: CurrentOwner,
) : GetClassSessionSummaryUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetClassSessionSummaryQuery): ClassSessionSummary {
        val ownerId = this.currentOwner.get()
        val classSessionId = ClassSessionId(query.id)
        val session =
            this.classSessionRepository.findById(ownerId, classSessionId)
                ?: throw FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)
        val entries = this.entryRepository.findByClassSession(ownerId, classSessionId)
        val tagIds = entries.flatMapTo(mutableSetOf()) { it.tagIds }
        return ClassSessionSummary.of(session, entries, this.taggedEntries.tagsOf(ownerId, tagIds))
    }
}
