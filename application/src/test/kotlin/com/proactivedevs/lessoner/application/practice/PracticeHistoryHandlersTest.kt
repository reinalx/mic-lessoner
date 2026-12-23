package com.proactivedevs.lessoner.application.practice

import com.proactivedevs.lessoner.application.ports.input.queries.getpracticeprogress.GetPracticeProgressHandler
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticeprogress.GetPracticeProgressQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listpracticeentries.ListPracticeEntriesHandler
import com.proactivedevs.lessoner.application.ports.input.queries.listpracticeentries.ListPracticeEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listpracticeentries.PracticeEntryFilter
import com.proactivedevs.lessoner.application.ports.input.queries.listpracticetests.ListPracticeTestsHandler
import com.proactivedevs.lessoner.application.ports.input.queries.listpracticetests.ListPracticeTestsQuery
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.readmodels.practice.EntriesByLevel
import com.proactivedevs.lessoner.application.readmodels.practice.PastTestCounts
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeMonthCount
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.MonthRange
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.PracticeEntry
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestOverview
import com.proactivedevs.lessoner.domain.practice.PracticeTestStatus
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

class PracticeHistoryHandlersTest {
    private val repository = mockk<PracticeRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val owner = OwnerId(Instancio.create(UUID::class.java))
    private val madrid = ZoneId.of("Europe/Madrid")

    init {
        every { currentOwner.get() } returns owner
    }

    private fun <T> page(
        items: List<T>,
        total: Long = items.size.toLong(),
    ) = SearchResult(items, total, 1, 0, 3)

    private fun overview(finishedAt: String) =
        PracticeTestOverview(
            PracticeTestId.new(),
            PracticeTestStatus.COMPLETED,
            Instant.parse(finishedAt),
            questions = 10,
            answered = 10,
            wrong = 5,
            elapsed = Duration.ofSeconds(60),
        )

    private fun givenProgress(completed: Int) {
        every { repository.countByLevel(owner) } returns EntriesByLevel(6, mapOf(ReviewLevel(2) to 4), 9)
        every { repository.countPastTests(owner) } returns PastTestCounts(completed, abandoned = 1)
        every { repository.findStrugglingEntries(owner, 0, 3) } returns page(emptyList<PracticeEntry>(), total = 7)
        every { repository.findPastTests(owner, 0, 3) } returns page(listOf(overview("2026-12-10T10:00:00Z")))
        every { repository.findLastCompletedTests(owner, 10) } returns
            List(completed) { overview("2026-12-10T10:00:00Z") }
    }

    @Test
    fun givenTheOwner_whenProgress_thenItHasEveryLevelAndTheTotals() {
        givenProgress(completed = 2)

        val progress = GetPracticeProgressHandler(repository, currentOwner).execute(GetPracticeProgressQuery)

        assertThat(progress.newEntries).isEqualTo(6)
        assertThat(progress.levels.map { it.entries }).containsExactly(0, 4, 0, 0, 0)
        assertThat(progress.masteredEntries).isEqualTo(9)
        assertThat(progress.strugglingEntries).isEqualTo(7)
        assertThat(progress.finishedTests).isEqualTo(3)
        assertThat(progress.results?.scorePercentage).isEqualTo(50)
        assertThat(progress.lastTests).hasSize(1)
    }

    @Test
    fun givenOneCompletedReview_whenProgress_thenThereAreNoResults() {
        givenProgress(completed = 1)

        val progress = GetPracticeProgressHandler(repository, currentOwner).execute(GetPracticeProgressQuery)

        assertThat(progress.results).isNull()
    }

    @Test
    fun givenAPageOfReviews_whenListed_thenEveryMonthOfItIsCountedInTheZoneAsked() {
        val tests = listOf(overview("2026-11-30T23:30:00Z"), overview("2026-11-10T10:00:00Z"))
        every { repository.findPastTests(owner, 0, 3) } returns page(tests)
        every { repository.countPastTests(owner) } returns PastTestCounts(completed = 5, abandoned = 2)
        val december = MonthRange.of(YearMonth.of(2026, 12), madrid)
        val november = MonthRange.of(YearMonth.of(2026, 11), madrid)
        every { repository.countPastTestsEndedBetween(owner, december.from, december.to) } returns 1
        every { repository.countPastTestsEndedBetween(owner, november.from, november.to) } returns 6

        val list = ListPracticeTestsHandler(repository, currentOwner).execute(ListPracticeTestsQuery(0, 3, madrid))

        assertThat(list.months)
            .containsExactly(
                PracticeMonthCount(YearMonth.of(2026, 12), 1),
                PracticeMonthCount(YearMonth.of(2026, 11), 6),
            )
        assertThat(list.abandonedTests).isEqualTo(2)
    }

    @Test
    fun givenAnEmptyPage_whenListed_thenNoMonthIsCounted() {
        every { repository.findPastTests(owner, 3, 3) } returns page(emptyList<PracticeTestOverview>())
        every { repository.countPastTests(owner) } returns PastTestCounts(completed = 0, abandoned = 0)

        val list = ListPracticeTestsHandler(repository, currentOwner).execute(ListPracticeTestsQuery(3, 3, madrid))

        assertThat(list.months).isEmpty()
        verify(exactly = 0) { repository.countPastTestsEndedBetween(any(), any(), any()) }
    }

    @Test
    fun givenEachFilter_whenListed_thenItAsksForThoseEntries() {
        val struggling = page(emptyList<PracticeEntry>(), total = 1)
        val mastered = page(emptyList<PracticeEntry>(), total = 2)
        every { repository.findStrugglingEntries(owner, 0, 3) } returns struggling
        every { repository.findMasteredEntries(owner, 0, 3) } returns mastered
        val handler = ListPracticeEntriesHandler(repository, currentOwner)

        assertThat(handler.execute(ListPracticeEntriesQuery(PracticeEntryFilter.STRUGGLING, 0, 3)))
            .isEqualTo(struggling)
        assertThat(handler.execute(ListPracticeEntriesQuery(PracticeEntryFilter.MASTERED, 0, 3))).isEqualTo(mastered)
    }
}
