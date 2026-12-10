package com.proactivedevs.lessoner.application.ports.input.queries.geterrorsbytag

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class GetErrorsByTagHandlerTest {
    private val metricsRepository = mockk<MetricsRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = GetErrorsByTagHandler(this.metricsRepository, this.tagRepository, this.currentOwner)
    private val owner = Instancio.create(OwnerId::class.java)
    private val grammar = Tag.create(owner, TagName.of("Gramática"), Instant.parse("2026-10-01T10:00:00Z"))
    private val vocabulary = Tag.create(owner, TagName.of("Vocabulario"), Instant.parse("2026-10-01T10:00:00Z"))
    private val query =
        GetErrorsByTagQuery(
            DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)),
            DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10)),
            ZoneId.of("Europe/Madrid"),
        )
    private val start = Instant.parse("2026-11-30T23:00:00Z")
    private val end = Instant.parse("2026-12-10T23:00:00Z")
    private val compareStart = Instant.parse("2026-10-31T23:00:00Z")
    private val compareEnd = Instant.parse("2026-11-10T23:00:00Z")

    private fun givenCounts(
        current: PeriodCounts,
        previous: PeriodCounts,
    ) {
        every { currentOwner.get() } returns owner
        every { metricsRepository.countBetween(owner, start, end) } returns current
        every { metricsRepository.countBetween(owner, compareStart, compareEnd) } returns previous
    }

    @Test
    fun givenBothPeriods_whenExecute_thenComparesTheTagsOfBothOfTheOwner() {
        // Given
        givenCounts(PeriodCounts(3, 0, 0, 0), PeriodCounts(5, 0, 0, 0))
        every { metricsRepository.countErrorsByTag(owner, start, end) } returns
            TagErrorCounts(mapOf(grammar.id to 3), 0)
        every { metricsRepository.countErrorsByTag(owner, compareStart, compareEnd) } returns
            TagErrorCounts(mapOf(vocabulary.id to 5), 0)
        every { tagRepository.findAllByIds(owner, setOf(grammar.id, vocabulary.id)) } returns
            listOf(grammar, vocabulary)

        // When
        val result = handler.execute(query)

        // Then
        assertThat(result.errors).isEqualTo(3)
        assertThat(result.previousErrors).isEqualTo(5)
        assertThat(result.tags)
            .extracting<Tag> { it.tag }
            .containsExactly(grammar, vocabulary)
    }

    @Test
    fun givenAnEmptyComparisonPeriod_whenExecute_thenDoesNotCompare() {
        // Given
        givenCounts(PeriodCounts(2, 0, 0, 0), PeriodCounts(0, 0, 0, 0))
        every { metricsRepository.countErrorsByTag(owner, start, end) } returns
            TagErrorCounts(mapOf(grammar.id to 2), 0)
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val result = handler.execute(query)

        // Then
        assertThat(result.previousErrors).isNull()
        assertThat(result.tags.single().previousErrors).isNull()
        verify(exactly = 0) { metricsRepository.countErrorsByTag(owner, compareStart, compareEnd) }
    }
}
