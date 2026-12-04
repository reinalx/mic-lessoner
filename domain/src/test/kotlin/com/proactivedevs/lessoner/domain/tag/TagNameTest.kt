package com.proactivedevs.lessoner.domain.tag

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class TagNameTest {
    @Test
    fun givenSurroundingSpaces_whenOf_thenTrims() {
        assertThat(TagName.of("  False friends ").value).isEqualTo("False friends")
    }

    @Test
    fun givenBlank_whenOf_thenFails() {
        assertThatThrownBy { TagName.of("   ") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenMaxLength_whenOf_thenAccepts() {
        assertThat(TagName.of("a".repeat(TagName.MAX_LENGTH)).value).hasSize(TagName.MAX_LENGTH)
    }

    @Test
    fun givenTooLong_whenOf_thenFails() {
        assertThatThrownBy { TagName.of("a".repeat(TagName.MAX_LENGTH + 1)) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenRepeatedInnerSpaces_whenOf_thenReducesThemToOne() {
        assertThat(TagName.of("  Inglés   de\t\u00a0oficina ").value).isEqualTo("Inglés de oficina")
    }

    @Test
    fun maxLength_isThirty() {
        assertThat(TagName.MAX_LENGTH).isEqualTo(30)
    }
}
