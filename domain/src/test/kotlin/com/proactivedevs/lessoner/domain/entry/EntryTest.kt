package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class EntryTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:15:30.123456789Z")

    private fun register(
        explanation: Explanation? = null,
        original: String = "I have 30 years",
    ) = Entry.register(owner, EntryText.of(original), EntryText.of("I am 30 years old"), explanation, now)

    @Test
    fun givenNow_whenRegister_thenAllDatesAreNowTruncatedToMicroseconds() {
        val entry = register()

        val expected = Instant.parse("2026-10-14T10:15:30.123456Z")
        assertThat(entry.occurredAt).isEqualTo(expected)
        assertThat(entry.createdAt).isEqualTo(expected)
        assertThat(entry.updatedAt).isEqualTo(expected)
        assertThat(entry.ownerId).isEqualTo(owner)
    }

    @Test
    fun givenTwoRegistrations_whenRegister_thenIdsDiffer() {
        assertThat(register().id).isNotEqualTo(register().id)
    }

    @Test
    fun givenNoExplanation_whenRegister_thenIsPending() {
        assertThat(register().isPending).isTrue()
    }

    @Test
    fun givenExplanation_whenRegister_thenIsNotPending() {
        assertThat(register(Explanation.of("Age goes with to be")).isPending).isFalse()
    }

    @Test
    fun givenSameContentWithOtherSpacing_whenFingerprint_thenEqual() {
        assertThat(register(original = "  I have 30 years ").registrationFingerprint())
            .isEqualTo(register().registrationFingerprint())
    }

    @Test
    fun givenOtherExplanation_whenFingerprint_thenDiffers() {
        assertThat(register(Explanation.of("x")).registrationFingerprint())
            .isNotEqualTo(register().registrationFingerprint())
    }
}
