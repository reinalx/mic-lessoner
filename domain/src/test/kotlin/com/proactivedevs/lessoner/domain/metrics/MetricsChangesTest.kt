package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class MetricsChangesTest {
    private fun metrics(
        errors: Int = 0,
        improvements: Int = 0,
        classes: Int = 0,
        errorsPerClass: String? = null,
        errorsPerImprovement: String? = null,
    ) = PeriodMetrics(
        errors,
        improvements,
        classes,
        errorsPerClass?.toBigDecimal(),
        errorsPerImprovement?.toBigDecimal(),
    )

    private fun change(
        difference: String,
        trend: Trend?,
    ) = IndicatorChange(BigDecimal(difference), trend)

    @Test
    fun givenALowerAverage_whenBetween_thenIsBetter() {
        // Given
        val current = metrics(errorsPerClass = "3.5")
        val previous = metrics(errorsPerClass = "5.0")

        // When
        val changes = MetricsChanges.between(current, previous, true)

        // Then
        assertThat(changes.errorsPerClass).isEqualTo(change("-1.5", Trend.BETTER))
    }

    @Test
    fun givenTheSameRatio_whenBetween_thenIsTheSame() {
        // Given
        val current = metrics(errorsPerImprovement = "2.3")
        val previous = metrics(errorsPerImprovement = "2.3")

        // When
        val changes = MetricsChanges.between(current, previous, true)

        // Then
        assertThat(changes.errorsPerImprovement).isEqualTo(change("0.0", Trend.SAME))
    }

    @Test
    fun givenMoreErrorsInRangesOfTheSameLength_whenBetween_thenIsWorse() {
        // Given
        val current = metrics(errors = 20)
        val previous = metrics(errors = 14)

        // When
        val changes = MetricsChanges.between(current, previous, true)

        // Then
        assertThat(changes.errors).isEqualTo(change("6", Trend.WORSE))
    }

    @Test
    fun givenRangesOfDifferentLength_whenBetween_thenOnlyTheErrorTotalIsNotJudged() {
        // Given
        val current = metrics(errors = 14, errorsPerClass = "3.0", errorsPerImprovement = "4.0")
        val previous = metrics(errors = 20, errorsPerClass = "5.0", errorsPerImprovement = "2.0")

        // When
        val changes = MetricsChanges.between(current, previous, false)

        // Then
        assertThat(changes.errors).isEqualTo(change("-6", null))
        assertThat(changes.errorsPerClass).isEqualTo(change("-2.0", Trend.BETTER))
        assertThat(changes.errorsPerImprovement).isEqualTo(change("2.0", Trend.WORSE))
    }

    @Test
    fun givenImprovementsAndClasses_whenBetween_thenTheyAreNeverJudged() {
        // Given
        val current = metrics(improvements = 6, classes = 4)
        val previous = metrics(improvements = 3, classes = 4)

        // When
        val changes = MetricsChanges.between(current, previous, true)

        // Then
        assertThat(changes.improvements).isEqualTo(change("3", null))
        assertThat(changes.classes).isEqualTo(change("0", null))
    }

    @Test
    fun givenAnAverageMissingInOnePeriod_whenBetween_thenItHasNoChange() {
        // Given
        val current = metrics(errorsPerClass = "3.5")
        val previous = metrics(errorsPerImprovement = "2.0")

        // When
        val changes = MetricsChanges.between(current, previous, true)

        // Then
        assertThat(changes.errorsPerClass).isNull()
        assertThat(changes.errorsPerImprovement).isNull()
    }
}
