package com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.PracticeSummary
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Service
class GetPracticeSummaryHandler(
    private val practiceRepository: PracticeRepository,
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : GetPracticeSummaryUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetPracticeSummaryQuery): PracticeSummary {
        val ownerId = this.currentOwner.get()
        val endOfToday = endOfToday(query.zone)
        val counts = this.practiceRepository.countReviews(ownerId, endOfToday)
        val nextReview =
            if (counts.isUpToDate) this.practiceRepository.nextReview(ownerId, endOfToday, query.zone) else null
        return PracticeSummary.of(
            counts = counts,
            finishedClassesSinceLastPractice = finishedClassesSinceLastPractice(ownerId),
            classInProgress = this.classSessionRepository.findActive(ownerId) != null,
            nextReview = nextReview,
            inProgressTest = this.practiceRepository.findTestInProgress(ownerId),
        )
    }

    private fun endOfToday(zone: ZoneId): Instant =
        LocalDate
            .now(this.clock.withZone(zone))
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()

    private fun finishedClassesSinceLastPractice(ownerId: OwnerId): Int {
        val since =
            PracticeSummary.practiceSince(
                this.practiceRepository.lastAnsweredAt(ownerId),
                this.practiceRepository.firstEntryAt(ownerId),
            )
        return since?.let { this.classSessionRepository.countFinishedEndedAfter(ownerId, it).toInt() } ?: 0
    }
}
