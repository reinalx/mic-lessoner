package com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class GetPracticeSummaryHandlerTest {
    private val practiceRepository = mockk<PracticeRepository>()
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val clock = Clock.fixed(Instant.parse("2026-12-11T23:30:00Z"), ZoneOffset.UTC)
    private val handler =
        GetPracticeSummaryHandler(this.practiceRepository, this.classSessionRepository, this.currentOwner, this.clock)
    private val owner = OwnerId(UUID.randomUUID())
    private val madrid = ZoneId.of("Europe/Madrid")
    private val endOfTodayInMadrid = Instant.parse("2026-12-12T23:00:00Z")
    private val somethingDue = ReviewCounts(total = 30, new = 6, recall = 12, mastered = 9)
    private val answeredAt = Instant.parse("2026-12-10T10:00:00Z")

    private fun givenState(
        counts: ReviewCounts,
        lastAnsweredAt: Instant? = answeredAt,
        firstEntryAt: Instant? = Instant.parse("2026-12-01T10:00:00Z"),
        classInProgress: Boolean = false,
        finishedClasses: Long = 0,
    ) {
        every { currentOwner.get() } returns owner
        every { practiceRepository.countReviews(owner, endOfTodayInMadrid) } returns counts
        every { practiceRepository.lastAnsweredAt(owner) } returns lastAnsweredAt
        every { practiceRepository.firstEntryAt(owner) } returns firstEntryAt
        every { practiceRepository.findTestInProgress(owner) } returns null
        every { classSessionRepository.countFinishedEndedAfter(owner, any()) } returns finishedClasses
        every { classSessionRepository.findActive(owner) } returns
            if (classInProgress) Instancio.create(ClassSession::class.java) else null
    }

    @Test
    fun givenAZone_whenExecute_thenComputesTodayWithTheClockInThatZone() {
        givenState(somethingDue)

        val summary = handler.execute(GetPracticeSummaryQuery(madrid))

        assertThat(summary.counts).isEqualTo(somethingDue)
        verify { practiceRepository.countReviews(owner, endOfTodayInMadrid) }
    }

    @Test
    fun givenSomethingDue_whenExecute_thenDoesNotAskForTheNextReview() {
        givenState(somethingDue)

        val summary = handler.execute(GetPracticeSummaryQuery(madrid))

        assertThat(summary.nextReview).isNull()
        verify(exactly = 0) { practiceRepository.nextReview(any(), any(), any()) }
    }

    @Test
    fun givenUpToDate_whenExecute_thenAsksForTheNextReview() {
        val next = NextReview(LocalDate.of(2026, 12, 17), 5)
        givenState(ReviewCounts(total = 8, new = 0, recall = 0, mastered = 2))
        every { practiceRepository.nextReview(owner, endOfTodayInMadrid, madrid) } returns next

        val summary = handler.execute(GetPracticeSummaryQuery(madrid))

        assertThat(summary.nextReview).isEqualTo(next)
    }

    @Test
    fun givenTwoClassesSinceTheLastAnswer_whenExecute_thenItIsTimeToReview() {
        givenState(somethingDue, finishedClasses = 2)

        val summary = handler.execute(GetPracticeSummaryQuery(madrid))

        assertThat(summary.finishedClassesSinceLastPractice).isEqualTo(2)
        assertThat(summary.reminder).isTrue()
        verify { classSessionRepository.countFinishedEndedAfter(owner, answeredAt) }
    }

    @Test
    fun givenNothingAnswered_whenExecute_thenCountsClassesSinceTheFirstEntry() {
        val firstEntryAt = Instant.parse("2026-12-01T10:00:00Z")
        givenState(somethingDue, lastAnsweredAt = null, firstEntryAt = firstEntryAt, finishedClasses = 1)

        val summary = handler.execute(GetPracticeSummaryQuery(madrid))

        assertThat(summary.finishedClassesSinceLastPractice).isEqualTo(1)
        verify { classSessionRepository.countFinishedEndedAfter(owner, firstEntryAt) }
    }

    @Test
    fun givenNoEntriesNorAnswers_whenExecute_thenDoesNotCountClasses() {
        givenState(ReviewCounts(0, 0, 0, 0), lastAnsweredAt = null, firstEntryAt = null)

        val summary = handler.execute(GetPracticeSummaryQuery(madrid))

        assertThat(summary.finishedClassesSinceLastPractice).isZero()
        verify(exactly = 0) { classSessionRepository.countFinishedEndedAfter(any(), any()) }
    }

    @Test
    fun givenAClassInProgress_whenExecute_thenItIsNotTimeToReview() {
        givenState(somethingDue, classInProgress = true, finishedClasses = 2)

        assertThat(handler.execute(GetPracticeSummaryQuery(madrid)).reminder).isFalse()
    }

    @Test
    fun givenATestInProgress_whenExecute_thenIncludesIt() {
        val progress = PracticeTestProgress(PracticeTestId(UUID.randomUUID()), 7, 20)
        givenState(somethingDue)
        every { practiceRepository.findTestInProgress(owner) } returns progress

        assertThat(handler.execute(GetPracticeSummaryQuery(madrid)).inProgressTest).isEqualTo(progress)
    }
}
