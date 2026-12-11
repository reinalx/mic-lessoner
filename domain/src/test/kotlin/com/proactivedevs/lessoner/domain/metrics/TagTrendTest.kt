package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TagTrendTest {
    @ParameterizedTest
    @CsvSource(
        "5, 4, UP",
        "20, 21, SAME",
        "21, 20, SAME",
        "9, 10, DOWN",
        "11, 10, UP",
        "4, 4, SAME",
        "2, 0, NEW",
        "0, 3, DOWN",
    )
    fun givenTwoCounts_whenBetween_thenOnlyADifferenceUnderTenPercentIsStable(
        errors: Int,
        previousErrors: Int,
        expected: TagTrend,
    ) {
        // When
        val trend = TagTrend.between(errors, previousErrors)

        // Then
        assertThat(trend).isEqualTo(expected)
    }
}
