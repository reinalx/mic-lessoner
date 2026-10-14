package com.proactivedevs.lessoner.domain.entry

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class ExplanationTest {
    @Test
    fun givenSurroundingSpaces_whenOfNullable_thenTrims() {
        assertThat(Explanation.ofNullable("  Use to be  ")?.value).isEqualTo("Use to be")
    }

    @Test
    fun givenBlankOrNull_whenOfNullable_thenNull() {
        assertThat(Explanation.ofNullable("   ")).isNull()
        assertThat(Explanation.ofNullable(null)).isNull()
    }

    @Test
    fun givenMaxLength_whenOfNullable_thenAccepts() {
        assertThat(Explanation.ofNullable("a".repeat(Explanation.MAX_LENGTH))).isNotNull()
    }

    @Test
    fun givenTooLong_whenOfNullable_thenFails() {
        assertThatThrownBy { Explanation.ofNullable("a".repeat(Explanation.MAX_LENGTH + 1)) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenBlank_whenOf_thenFails() {
        assertThatThrownBy { Explanation.of(" ") }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
