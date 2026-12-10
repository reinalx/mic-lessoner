package com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class GetMetricsSummaryHandlerTest {
    private val metricsRepository = mockk<MetricsRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = GetMetricsSummaryHandler(this.metricsRepository, this.currentOwner)
    private val owner = OwnerId(UUID.randomUUID())
    private val period = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
    private val comparisonPeriod = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10))
    private val query = GetMetricsSummaryQuery(period, comparisonPeriod, ZoneId.of("Europe/Madrid"))

    private fun givenCounts(
        current: PeriodCounts,
        previous: PeriodCounts,
    ) {
        every { currentOwner.get() } returns owner
        every {
            metricsRepository.countBetween(
                owner,
                Instant.parse("2026-11-30T23:00:00Z"),
                Instant.parse("2026-12-10T23:00:00Z"),
            )
        } returns current
        every {
            metricsRepository.countBetween(
                owner,
                Instant.parse("2026-10-31T23:00:00Z"),
                Instant.parse("2026-11-10T23:00:00Z"),
            )
        } returns previous
    }

    @Test
    fun givenBothPeriods_whenExecute_thenSummarizesTheOwnersCountsOfEachOne() {
        // Given
        val current = Instancio.create(PeriodCounts::class.java)
        val previous = Instancio.create(PeriodCounts::class.java)
        givenCounts(current, previous)

        // When
        val summary = handler.execute(query)

        // Then
        assertThat(summary).isEqualTo(MetricsSummary.of(period, comparisonPeriod, current, previous))
    }

    @Test
    fun givenAnEmptyComparisonPeriod_whenExecute_thenHasNothingToCompareWith() {
        // Given
        givenCounts(Instancio.create(PeriodCounts::class.java), PeriodCounts(0, 0, 0, 0))

        // When
        val summary = handler.execute(query)

        // Then
        assertThat(summary.previous).isNull()
        assertThat(summary.changes).isNull()
    }
}
