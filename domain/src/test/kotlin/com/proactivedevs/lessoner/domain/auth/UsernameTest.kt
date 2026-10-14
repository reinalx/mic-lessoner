package com.proactivedevs.lessoner.domain.auth

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class UsernameTest {
    @Test
    fun givenMixedCaseAndSurroundingSpaces_whenOf_thenIsTrimmedAndLowerCased() {
        // When
        val username = Username.of("  LeSsOnEr ")

        // Then
        assertThat(username.value).isEqualTo("lessoner")
    }

    @Test
    fun givenSameNameWithOtherCaseAndSpaces_whenOf_thenAreEqual() {
        // When
        val first = Username.of("Lessoner")
        val second = Username.of(" lessoner  ")

        // Then
        assertThat(first).isEqualTo(second)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "   "])
    fun givenBlank_whenOfOrNull_thenReturnsNull(raw: String) {
        // When / Then
        assertThat(Username.ofOrNull(raw)).isNull()
    }

    @Test
    fun givenMoreThanMaxLengthCharacters_whenOfOrNull_thenReturnsNull() {
        // Given
        val raw = "a".repeat(Username.MAX_LENGTH + 1)

        // When / Then
        assertThat(Username.ofOrNull(raw)).isNull()
    }

    @Test
    fun givenExactlyMaxLengthCharacters_whenOf_thenIsAccepted() {
        // Given
        val raw = "a".repeat(Username.MAX_LENGTH)

        // When / Then
        assertThat(Username.of(raw).value).isEqualTo(raw)
    }

    @Test
    fun givenBlank_whenOf_thenFails() {
        // When / Then
        assertThatThrownBy { Username.of(" ") }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
