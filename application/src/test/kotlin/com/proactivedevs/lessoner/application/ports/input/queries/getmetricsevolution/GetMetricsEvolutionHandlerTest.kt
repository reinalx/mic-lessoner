package com.proactivedevs.lessoner.application.ports.input.queries.getmetricsevolution

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.EvolutionGranularity
import com.proactivedevs.lessoner.domain.metrics.EvolutionPeriods
import com.proactivedevs.lessoner.domain.metrics.MetricsEvolution
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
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

class GetMetricsEvolutionHandlerTest {
    private val metricsRepository = mockk<MetricsRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val clock = Clock.fixed(Instant.parse("2026-12-13T23:30:00Z"), ZoneOffset.UTC)
    private val handler = GetMetricsEvolutionHandler(this.metricsRepository, this.currentOwner, this.clock)
    private val owner = OwnerId(UUID.randomUUID())
    private val zone = ZoneId.of("Europe/Madrid")
    private val selection = DateRange(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14))
    private val query = GetMetricsEvolutionQuery(selection, EvolutionGranularity.WEEK, zone)
    private val counts = Instancio.create(PeriodCounts::class.java)

    private fun givenActivitySince(firstActivity: Instant?) {
        every { currentOwner.get() } returns owner
        every { metricsRepository.countBetween(owner, any(), any()) } returns counts
        every { metricsRepository.firstActivityAt(owner) } returns firstActivity
    }

    @Test
    fun givenActivity_whenExecute_thenComposesTheEvolutionWithTodayAndTheFirstActivityInTheZone() {
        // Given
        givenActivitySince(Instant.parse("2026-11-08T23:30:00Z"))

        // When
        val evolution = handler.execute(query)

        // Then
        assertThat(evolution).isEqualTo(
            MetricsEvolution.of(
                granularity = EvolutionGranularity.WEEK,
                counted =
                    EvolutionPeriods.endingAt(selection.to, EvolutionGranularity.WEEK).map { it to counts },
                selection = selection,
                today = LocalDate.of(2026, 12, 14),
                firstActivity = LocalDate.of(2026, 11, 9),
            ),
        )
        verify(exactly = 12) { metricsRepository.countBetween(owner, any(), any()) }
        verify {
            metricsRepository.countBetween(
                owner,
                Instant.parse("2026-12-13T23:00:00Z"),
                Instant.parse("2026-12-20T23:00:00Z"),
            )
        }
    }

    @Test
    fun givenNoActivity_whenExecute_thenHasNoPeriods() {
        // Given
        givenActivitySince(null)

        // When
        val evolution = handler.execute(query)

        // Then
        assertThat(evolution.periods).isEmpty()
    }
}
