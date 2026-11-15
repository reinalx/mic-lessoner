package com.proactivedevs.lessoner.domain.idempotency

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class RequestFingerprintTest {
    @Test
    fun givenSameParts_whenOf_thenEqual() {
        assertThat(RequestFingerprint.of("a", "b", null)).isEqualTo(RequestFingerprint.of("a", "b", null))
    }

    @Test
    fun givenPartsSplitDifferently_whenOf_thenDiffer() {
        assertThat(RequestFingerprint.of("ab", "c")).isNotEqualTo(RequestFingerprint.of("a", "bc"))
    }

    @Test
    fun givenNullAndEmpty_whenOf_thenDiffer() {
        assertThat(RequestFingerprint.of("a", null)).isNotEqualTo(RequestFingerprint.of("a", ""))
    }

    @Test
    fun givenParts_whenOf_thenIsSha256InHexadecimal() {
        assertThat(RequestFingerprint.of("a").value).matches("[0-9a-f]{64}")
    }

    @Test
    fun givenStoredValue_whenRestore_thenKeepsTheValue() {
        val fingerprint = RequestFingerprint.of("a")

        assertThat(RequestFingerprint.restore(fingerprint.value)).isEqualTo(fingerprint)
    }

    @Test
    fun givenNotAFingerprint_whenRestore_thenFails() {
        assertThatThrownBy { RequestFingerprint.restore("nope") }.isInstanceOf(IllegalArgumentException::class.java)
    }
}
