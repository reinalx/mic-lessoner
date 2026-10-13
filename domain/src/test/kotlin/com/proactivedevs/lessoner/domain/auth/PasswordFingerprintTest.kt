package com.proactivedevs.lessoner.domain.auth

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class PasswordFingerprintTest {
    @Test
    fun givenSameHash_whenOf_thenFingerprintsAreEqual() {
        // When
        val first = PasswordFingerprint.of("\$2a\$10\$abc")
        val second = PasswordFingerprint.of("\$2a\$10\$abc")

        // Then
        assertThat(first).isEqualTo(second)
    }

    @Test
    fun givenDifferentHashes_whenOf_thenFingerprintsDiffer() {
        // When
        val first = PasswordFingerprint.of("\$2a\$10\$abc")
        val second = PasswordFingerprint.of("\$2a\$10\$abd")

        // Then
        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun givenAnyHash_whenOf_thenIsSha256InLowerCaseHexadecimal() {
        // When
        val fingerprint = PasswordFingerprint.of("any hash")

        // Then
        assertThat(fingerprint.value).matches("[0-9a-f]{64}")
        assertThat(fingerprint.value).isEqualTo("804f4dff5c4676f072622502feed4d9b9d4b996ad95ed3da56d809a3a32e04c2")
    }

    @Test
    fun givenStoredValue_whenRestore_thenKeepsTheValue() {
        // Given
        val fingerprint = PasswordFingerprint.of("any hash")

        // When
        val restored = PasswordFingerprint.restore(fingerprint.value)

        // Then
        assertThat(restored).isEqualTo(fingerprint)
    }

    @Test
    fun givenNotAFingerprint_whenRestore_thenFails() {
        // When / Then
        assertThatThrownBy { PasswordFingerprint.restore("not hexadecimal") }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
