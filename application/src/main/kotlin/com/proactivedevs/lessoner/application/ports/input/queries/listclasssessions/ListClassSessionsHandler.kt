package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessions

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionList
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionMonthCount
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionOverview
import com.proactivedevs.lessoner.domain.classsession.MonthRange
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListClassSessionsHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val entryRepository: EntryRepository,
    private val currentOwner: CurrentOwner,
) : ListClassSessionsUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListClassSessionsQuery): ClassSessionList {
        val ownerId = this.currentOwner.get()
        val finished = this.classSessionRepository.findFinished(ownerId, query.page, query.size)
        val entriesBySession = entriesBySession(ownerId, finished.items)
        val overviews = finished.items.map { ClassSessionOverview.of(it, entriesBySession[it.id].orEmpty()) }
        val months =
            finished.items
                .map { it.startMonth(query.zone) }
                .distinct()
                .map { month ->
                    val range = MonthRange.of(month, query.zone)
                    ClassSessionMonthCount(
                        month,
                        this.classSessionRepository.countFinishedStartedBetween(ownerId, range.from, range.to),
                    )
                }
        return ClassSessionList(
            page =
                SearchResult(
                    items = overviews,
                    totalElements = finished.totalElements,
                    totalPages = finished.totalPages,
                    page = finished.page,
                    size = finished.size,
                ),
            months = months,
        )
    }

    private fun entriesBySession(
        ownerId: OwnerId,
        sessions: List<ClassSession>,
    ) = if (sessions.isEmpty()) {
        emptyMap()
    } else {
        this.entryRepository
            .findByClassSessions(ownerId, sessions.map { it.id })
            .groupBy { requireNotNull(it.classSessionId) }
    }
}
