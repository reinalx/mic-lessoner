package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.entry.IdempotentEntry
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class RegisterEntryHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val now = Instant.parse("2026-10-14T10:00:00Z")
    private val handler =
        RegisterEntryHandler(this.entryRepository, this.currentOwner, Clock.fixed(this.now, ZoneOffset.UTC))
    private val owner = OwnerId(UUID.randomUUID())
    private val key = IdempotencyKey(UUID.randomUUID())
    private val command = RegisterEntryCommand(this.key, " I have 30 years ", "I am 30 years old", null)

    private fun existing(fingerprint: RequestFingerprint) =
        IdempotentEntry(
            Entry.register(
                this.owner,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                this.now,
            ),
            fingerprint,
        )

    @Test
    fun givenNewKey_whenExecute_thenRegistersWithOwnerAndClockDate() {
        // Given
        every { currentOwner.get() } returns owner
        val saved = slot<Entry>()
        every { entryRepository.insertIfAbsent(capture(saved), key, any()) } returns true

        // When
        val result = this.handler.execute(this.command)

        // Then
        assertThat(result.replayed).isFalse()
        assertThat(result.entry).isEqualTo(saved.captured)
        assertThat(result.entry.ownerId).isEqualTo(owner)
        assertThat(result.entry.occurredAt).isEqualTo(now)
        assertThat(result.entry.originalText.value).isEqualTo("I have 30 years")
    }

    @Test
    fun givenUsedKeyWithSameContent_whenExecute_thenReturnsTheStoredEntryAsReplayed() {
        // Given
        every { currentOwner.get() } returns owner
        every { entryRepository.insertIfAbsent(any(), key, any()) } returns false
        val stored = existing(RequestFingerprint.of("I have 30 years", "I am 30 years old", null))
        every { entryRepository.findByIdempotencyKey(owner, key) } returns stored

        // When
        val result = this.handler.execute(this.command)

        // Then
        assertThat(result.replayed).isTrue()
        assertThat(result.entry).isEqualTo(stored.entry)
    }

    @Test
    fun givenUsedKeyWithOtherContent_whenExecute_thenFailsWithKeyReused() {
        // Given
        every { currentOwner.get() } returns owner
        every { entryRepository.insertIfAbsent(any(), key, any()) } returns false
        every { entryRepository.findByIdempotencyKey(owner, key) } returns
            existing(Instancio.create(RequestFingerprint::class.java))

        // When / Then
        assertThatThrownBy { this.handler.execute(this.command) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED.code)
            }
    }

    @Test
    fun givenNoSession_whenExecute_thenPropagatesWithoutTouchingTheRepository() {
        // Given
        every { currentOwner.get() } throws FunctionalException(ErrorCode.UNAUTHENTICATED)

        // When / Then
        assertThatThrownBy { this.handler.execute(this.command) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.UNAUTHENTICATED.code)
            }
        verify(exactly = 0) { entryRepository.insertIfAbsent(any(), any(), any()) }
    }
}
