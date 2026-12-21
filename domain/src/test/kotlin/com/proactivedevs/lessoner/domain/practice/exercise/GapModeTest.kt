package com.proactivedevs.lessoner.domain.practice.exercise

import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class GapModeTest {
    @ParameterizedTest
    @CsvSource(
        "1,false,CHOICE",
        "1,true,CHOICE",
        "2,false,CHOICE",
        "2,true,WRITE",
        "3,false,WRITE",
        "5,false,WRITE",
    )
    fun givenALevel_whenOf_thenDecidesHowToFillTheGap(
        level: Int,
        inTopErrorTags: Boolean,
        expected: GapMode,
    ) {
        val memory = MemoryState.NEW.copy(level = ReviewLevel(level))

        assertThat(GapMode.of(memory, inTopErrorTags)).isEqualTo(expected)
    }

    @Test
    fun givenANewEntry_whenOf_thenOptions() {
        assertThat(GapMode.of(null, inTopErrorTags = true)).isEqualTo(GapMode.CHOICE)
    }

    @Test
    fun givenAMasteredEntry_whenOf_thenWriting() {
        val memory = MemoryState.NEW.copy(mastered = true)

        assertThat(GapMode.of(memory, inTopErrorTags = false)).isEqualTo(GapMode.WRITE)
    }

    @Test
    fun givenAnEntryRecovering_whenOf_thenOptionsWhateverItsLevel() {
        val memory = MemoryState.NEW.copy(level = ReviewLevel.LAST, writingFailureStreak = 2, recoveryHits = 1)

        assertThat(GapMode.of(memory, inTopErrorTags = true)).isEqualTo(GapMode.CHOICE)
    }
}
