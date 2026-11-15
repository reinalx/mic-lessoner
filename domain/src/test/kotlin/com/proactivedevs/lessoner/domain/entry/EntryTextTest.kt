package com.proactivedevs.lessoner.domain.entry

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class EntryTextTest {
    @Test
    fun givenSurroundingSpaces_whenOf_thenTrims() {
        assertThat(EntryText.of("  I have 30 years  ").value).isEqualTo("I have 30 years")
    }

    @Test
    fun givenBlank_whenOf_thenFails() {
        assertThatThrownBy { EntryText.of("   ") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenMaxLength_whenOf_thenAccepts() {
        assertThat(EntryText.of("a".repeat(EntryText.MAX_LENGTH)).value).hasSize(EntryText.MAX_LENGTH)
    }

    @Test
    fun givenTooLong_whenOf_thenFails() {
        assertThatThrownBy { EntryText.of("a".repeat(EntryText.MAX_LENGTH + 1)) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
