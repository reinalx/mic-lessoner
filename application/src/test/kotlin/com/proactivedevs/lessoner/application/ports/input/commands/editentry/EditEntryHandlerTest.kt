package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class EditEntryHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val registeredAt = Instant.parse("2026-10-14T10:00:00Z")
    private val now = Instant.parse("2026-10-15T09:00:00Z")
    private val handler =
        EditEntryHandler(this.entryRepository, this.currentOwner, Clock.fixed(this.now, ZoneOffset.UTC))
    private val owner = OwnerId(UUID.randomUUID())
    private val entry =
        Entry.register(
            this.owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            Explanation.of("Age goes with to be"),
            this.registeredAt,
        )

    private fun command(
        originalText: String? = null,
        correctedText: String? = null,
        explanation: String? = null,
    ) = EditEntryCommand(this.entry.id.value, originalText, correctedText, explanation)

    private fun givenStoredEntry() {
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns entry
    }

    @Test
    fun givenMissingEntry_whenExecute_thenFailsWithEntryNotFoundWithoutUpdate() {
        // Given
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns null

        // When / Then
        assertThatThrownBy { this.handler.execute(command(correctedText = "x")) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.ENTRY_NOT_FOUND.code)
            }
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @Test
    fun givenChanges_whenExecute_thenUpdatesWithClockDateAndReturnsTheEntry() {
        // Given
        givenStoredEntry()
        val updated = slot<Entry>()
        every { entryRepository.update(capture(updated)) } just runs

        // When
        val result = this.handler.execute(command(correctedText = " I am thirty "))

        // Then
        assertThat(result).isEqualTo(updated.captured)
        assertThat(result.correctedText.value).isEqualTo("I am thirty")
        assertThat(result.updatedAt).isEqualTo(now)
        assertThat(result.explanation).isEqualTo(entry.explanation)
    }

    @Test
    fun givenNullExplanation_whenExecute_thenKeepsIt() {
        // Given
        givenStoredEntry()

        // When
        val result = this.handler.execute(command())

        // Then
        assertThat(result).isSameAs(entry)
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @Test
    fun givenBlankExplanation_whenExecute_thenRemovesIt() {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        val result = this.handler.execute(command(explanation = "   "))

        // Then
        assertThat(result.explanation).isNull()
        assertThat(result.isPending).isTrue()
    }

    @Test
    fun givenSameValues_whenExecute_thenDoesNotUpdate() {
        // Given
        givenStoredEntry()

        // When
        val result = this.handler.execute(command(correctedText = "I am 30 years old"))

        // Then
        assertThat(result.updatedAt).isEqualTo(registeredAt)
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @Test
    fun givenNoSession_whenExecute_thenPropagatesWithoutTouchingTheRepository() {
        // Given
        every { currentOwner.get() } throws FunctionalException(ErrorCode.UNAUTHENTICATED)

        // When / Then
        assertThatThrownBy { this.handler.execute(command()) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.UNAUTHENTICATED.code)
            }
        verify(exactly = 0) { entryRepository.findForUpdate(any(), any()) }
    }
}
