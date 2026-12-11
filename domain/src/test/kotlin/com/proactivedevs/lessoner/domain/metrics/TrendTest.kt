package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal

class TrendTest {
    @ParameterizedTest
    @CsvSource(
        "4.3, 5.8, BETTER",
        "4.6, 5.0, SAME",
        "4.5, 5.0, BETTER",
        "5.4, 5.0, SAME",
        "5.5, 5.0, WORSE",
        "0.0, 0.0, SAME",
        "1.0, 0.0, WORSE",
    )
    fun givenTwoAverages_whenBetweenAverages_thenOnlyJudgesADifferenceOfTenPercentOrMore(
        current: BigDecimal,
        previous: BigDecimal,
        expected: Trend,
    ) {
        // When
        val trend = Trend.betweenAverages(current, previous)

        // Then
        assertThat(trend).isEqualTo(expected)
    }
}
