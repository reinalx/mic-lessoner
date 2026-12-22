package com.proactivedevs.lessoner.domain.practice

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration

class ReviewLevelTest {
    @ParameterizedTest
    @CsvSource("1,1", "2,3", "3,7", "4,14", "5,30")
    fun givenALevel_whenInterval_thenItIsItsNumberOfDays(
        level: Int,
        days: Long,
    ) {
        assertThat(ReviewLevel(level).interval).isEqualTo(Duration.ofDays(days))
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 6, -1])
    fun givenALevelOutOfRange_whenCreated_thenItIsRejected(level: Int) {
        assertThatThrownBy { ReviewLevel(level) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenTheLimits_whenRead_thenTheyAreTheFirstAndTheLastLevel() {
        assertThat(ReviewLevel.FIRST.value).isEqualTo(1)
        assertThat(ReviewLevel.LAST.value).isEqualTo(5)
    }
}
