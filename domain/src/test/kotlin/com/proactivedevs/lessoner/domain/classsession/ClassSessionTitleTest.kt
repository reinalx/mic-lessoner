package com.proactivedevs.lessoner.domain.classsession

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

class ClassSessionTitleTest {
    @Test
    fun givenSurroundingSpaces_whenOf_thenIsTrimmed() {
        // When
        val value = ClassSessionTitle.of("  Passive voice  ")

        // Then
        assertThat(value.value).isEqualTo("Passive voice")
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["", "   "])
    fun givenNullOrBlank_whenOfOrNull_thenReturnsNull(raw: String?) {
        // When / Then
        assertThat(ClassSessionTitle.ofOrNull(raw)).isNull()
    }

    @Test
    fun givenBlank_whenOf_thenFails() {
        // When / Then
        assertThatThrownBy { ClassSessionTitle.of(" ") }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenExactlyMaxLengthCharacters_whenOf_thenIsAccepted() {
        // Given
        val raw = "a".repeat(ClassSessionTitle.MAX_LENGTH)

        // When / Then
        assertThat(ClassSessionTitle.of(raw).value).isEqualTo(raw)
    }

    @Test
    fun givenMoreThanMaxLengthCharacters_whenOfOrNull_thenFails() {
        // Given
        val raw = "a".repeat(ClassSessionTitle.MAX_LENGTH + 1)

        // When / Then
        assertThatThrownBy { ClassSessionTitle.ofOrNull(raw) }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
