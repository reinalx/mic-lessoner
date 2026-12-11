package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal
import java.time.LocalDate

class MetricsEvolutionTest {
    private val today = LocalDate.of(2026, 12, 10)
    private val longAgo = LocalDate.of(2025, 1, 1)

    @Test
    fun givenToday_whenOf_thenOnlyItsPeriodIsInProgress() {
        // When
        val evolution = evolutionOf(EvolutionGranularity.WEEK)

        // Then
        assertThat(evolution.periods.filter { it.inProgress }.map { it.period.from })
            .containsExactly(LocalDate.of(2026, 12, 7))
    }

    @Test
    fun givenASelection_whenOf_thenMarksThePeriodsSharingADayWithIt() {
        // Given
        val selection = DateRange(LocalDate.of(2026, 9, 30), this.today)

        // When
        val evolution = evolutionOf(EvolutionGranularity.MONTH, selection = selection)

        // Then
        assertThat(evolution.periods.filter { it.inSelection }.map { it.period.from.monthValue })
            .containsExactly(9, 10, 11, 12)
    }

    @ParameterizedTest
    @CsvSource("WEEK, 4", "MONTH, 3")
    fun givenTwelvePeriods_whenOf_thenTheLastTwoBlocksAreRecentAndPrevious(
        granularity: EvolutionGranularity,
        size: Int,
    ) {
        // When
        val evolution = evolutionOf(granularity)

        // Then
        val expected =
            List(12 - 2 * size) { null } +
                List(size) { TrendBlock.PREVIOUS } +
                List(size) { TrendBlock.RECENT }
        assertThat(evolution.periods.map { it.block }).isEqualTo(expected)
        assertThat(evolution.trend.recent.period)
            .isEqualTo(DateRange(evolution.periods[12 - size].period.from, evolution.periods[11].period.to))
        assertThat(evolution.trend.previous.period.to)
            .isEqualTo(
                evolution.trend.recent.period.from
                    .minusDays(1),
            )
    }

    @Test
    fun givenClassesInBothBlocks_whenOf_thenJudgesTheRecentAverage() {
        // Given
        val counts = mapOf(6 to classes(11, 64), 9 to classes(12, 52))

        // When
        val trend = evolutionOf(EvolutionGranularity.MONTH, counts).trend

        // Then
        assertThat(trend.recent.errorsPerClass).isEqualTo(BigDecimal("4.3"))
        assertThat(trend.previous.errorsPerClass).isEqualTo(BigDecimal("5.8"))
        assertThat(trend.difference).isEqualTo(BigDecimal("-1.5"))
        assertThat(trend.trend).isEqualTo(Trend.BETTER)
    }

    @Test
    fun givenABlockWithoutClasses_whenOf_thenThereIsNoVerdict() {
        // Given
        val counts = mapOf(11 to classes(1, 3))

        // When
        val trend = evolutionOf(EvolutionGranularity.WEEK, counts).trend

        // Then
        assertThat(trend.previous.classes).isZero()
        assertThat(trend.previous.errorsPerClass).isNull()
        assertThat(trend.difference).isNull()
        assertThat(trend.trend).isNull()
    }

    @Test
    fun givenAPeriodWithoutClassesInBetween_whenOf_thenComparesWithTheLastOneThatHadThem() {
        // Given
        val counts = mapOf(8 to classes(1, 6), 10 to classes(2, 11))

        // When
        val periods = evolutionOf(EvolutionGranularity.WEEK, counts).periods

        // Then
        assertThat(periods[10].comparison)
            .isEqualTo(PeriodComparison(periods[8].period, BigDecimal("6.0"), BigDecimal("-0.5"), Trend.SAME))
        assertThat(periods[8].comparison).isNull()
        assertThat(periods[9].comparison).isNull()
        assertThat(periods[11].comparison).isNull()
    }

    @Test
    fun givenAFirstActivityInTheSeries_whenOf_thenStartsInItsPeriod() {
        // Given
        val firstActivity = LocalDate.of(2026, 11, 8)

        // When
        val evolution = evolutionOf(EvolutionGranularity.WEEK, firstActivity = firstActivity)

        // Then
        assertThat(evolution.periods).hasSize(6)
        assertThat(
            evolution.periods
                .first()
                .period.from,
        ).isEqualTo(LocalDate.of(2026, 11, 2))
    }

    @ParameterizedTest
    @CsvSource(value = ["null", "2026-12-14"], nullValues = ["null"])
    fun givenNoActivityUntilTheLastPeriod_whenOf_thenHasNoPeriods(firstActivity: LocalDate?) {
        // When
        val evolution = evolutionOf(EvolutionGranularity.WEEK, firstActivity = firstActivity)

        // Then
        assertThat(evolution.periods).isEmpty()
        assertThat(evolution.trend.trend).isNull()
    }

    private fun evolutionOf(
        granularity: EvolutionGranularity,
        countsByIndex: Map<Int, PeriodCounts> = emptyMap(),
        selection: DateRange = DateRange(this.today, this.today),
        firstActivity: LocalDate? = this.longAgo,
    ): MetricsEvolution =
        MetricsEvolution.of(
            granularity = granularity,
            counted =
                EvolutionPeriods.endingAt(this.today, granularity).mapIndexed { index, period ->
                    period to (countsByIndex[index] ?: PeriodCounts(0, 0, 0, 0))
                },
            selection = selection,
            today = this.today,
            firstActivity = firstActivity,
        )

    private fun classes(
        classes: Int,
        errors: Int,
    ) = PeriodCounts(errors, 0, classes, errors)
}
