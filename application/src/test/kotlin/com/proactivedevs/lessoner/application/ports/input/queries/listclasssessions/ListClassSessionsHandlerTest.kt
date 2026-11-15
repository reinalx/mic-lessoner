package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessions

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionMonthCount
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

class ListClassSessionsHandlerTest {
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val entryRepository = mockk<EntryRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = ListClassSessionsHandler(this.classSessionRepository, this.entryRepository, this.currentOwner)
    private val owner = OwnerId(UUID.randomUUID())
    private val madrid = ZoneId.of("Europe/Madrid")

    private fun session(startedAt: String): ClassSession {
        val start = Instant.parse(startedAt)
        return ClassSession(ClassSessionId.new(), owner, null, null, start, start.plusSeconds(65 * 60))
    }

    private fun entry(session: ClassSession) =
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            emptySet(),
            session.copy(endedAt = null),
            session.startedAt,
        )

    private fun page(
        vararg sessions: ClassSession,
        totalElements: Long = sessions.size.toLong(),
    ) = SearchResult(sessions.toList(), totalElements, 3, 1, 20)

    private fun givenCount(
        month: YearMonth,
        count: Long,
    ) {
        every {
            classSessionRepository.countFinishedStartedBetween(
                owner,
                month.atDay(1).atStartOfDay(madrid).toInstant(),
                month
                    .plusMonths(1)
                    .atDay(1)
                    .atStartOfDay(madrid)
                    .toInstant(),
            )
        } returns count
    }

    @Test
    fun givenAPage_whenExecute_thenOverviewsKeepTheOrderOfThePageWithTheirOwnEntries() {
        // Given
        val latest = session("2026-10-13T18:00:00Z")
        val oldest = session("2026-10-01T18:00:00Z")
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findFinished(owner, 1, 20) } returns page(latest, oldest, totalElements = 45)
        every { entryRepository.findByClassSessions(owner, listOf(latest.id, oldest.id)) } returns
            listOf(entry(oldest), entry(latest), entry(oldest))
        givenCount(YearMonth.of(2026, 10), 4)

        // When
        val result = this.handler.execute(ListClassSessionsQuery(1, 20, madrid))

        // Then
        assertThat(result.page.items.map { it.session }).containsExactly(latest, oldest)
        assertThat(result.page.items.map { it.stats.entryCount }).containsExactly(1, 2)
        assertThat(result.page.items.map { it.durationMinutes }).containsOnly(65)
        assertThat(result.page).extracting("totalElements", "totalPages", "page", "size").containsExactly(45L, 3, 1, 20)
        verify(exactly = 1) { entryRepository.findByClassSessions(any(), any()) }
    }

    @Test
    fun givenASessionWithoutEntries_whenExecute_thenItsStatsAreZero() {
        // Given
        val only = session("2026-10-13T18:00:00Z")
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findFinished(owner, 0, 20) } returns page(only)
        every { entryRepository.findByClassSessions(owner, listOf(only.id)) } returns emptyList()
        givenCount(YearMonth.of(2026, 10), 1)

        // When
        val result = this.handler.execute(ListClassSessionsQuery(0, 20, madrid))

        // Then
        assertThat(
            result.page.items
                .single()
                .stats.entryCount,
        ).isZero()
    }

    @Test
    fun givenSessionsOfSeveralMonths_whenExecute_thenOneCountPerMonthMostRecentFirstInTheRequestedZone() {
        // Given
        val november = session("2026-10-31T23:30:00Z")
        val october = session("2026-10-31T10:00:00Z")
        val octoberAgain = session("2026-10-02T10:00:00Z")
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findFinished(owner, 0, 20) } returns page(november, october, octoberAgain)
        every { entryRepository.findByClassSessions(owner, any()) } returns emptyList()
        givenCount(YearMonth.of(2026, 11), 1)
        givenCount(YearMonth.of(2026, 10), 4)

        // When
        val result = this.handler.execute(ListClassSessionsQuery(0, 20, madrid))

        // Then
        assertThat(result.months)
            .containsExactly(
                ClassSessionMonthCount(YearMonth.of(2026, 11), 1),
                ClassSessionMonthCount(YearMonth.of(2026, 10), 4),
            )
        verify(exactly = 2) { classSessionRepository.countFinishedStartedBetween(owner, any(), any()) }
    }

    @Test
    fun givenAnEmptyPage_whenExecute_thenReadsNoEntriesAndHasNoMonths() {
        // Given
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findFinished(owner, 3, 20) } returns SearchResult(emptyList(), 45, 3, 3, 20)

        // When
        val result = this.handler.execute(ListClassSessionsQuery(3, 20, madrid))

        // Then
        assertThat(result.page.items).isEmpty()
        assertThat(result.months).isEmpty()
        verify(exactly = 0) { entryRepository.findByClassSessions(any(), any()) }
        verify(exactly = 0) { classSessionRepository.countFinishedStartedBetween(any(), any(), any()) }
    }
}
