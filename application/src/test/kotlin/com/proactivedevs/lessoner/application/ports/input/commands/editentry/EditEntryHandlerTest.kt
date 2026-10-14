package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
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
    private val tagRepository = mockk<TagRepository>()
    private val registeredAt = Instant.parse("2026-10-14T10:00:00Z")
    private val now = Instant.parse("2026-10-15T09:00:00Z")
    private val handler =
        EditEntryHandler(
            this.entryRepository,
            this.currentOwner,
            TaggedEntries(this.tagRepository),
            Clock.fixed(this.now, ZoneOffset.UTC),
        )
    private val owner = OwnerId(UUID.randomUUID())
    private val grammar = Tag.create(this.owner, TagName.of("Gramática"), TagColor.INDIGO, this.registeredAt)
    private val vocabulary = Tag.create(this.owner, TagName.of("Vocabulario"), TagColor.PINK, this.registeredAt)
    private val entry =
        Entry.register(
            this.owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            Explanation.of("Age goes with to be"),
            setOf(this.grammar.id),
            null,
            this.registeredAt,
        )

    private fun command(
        originalText: String? = null,
        correctedText: String? = null,
        explanation: String? = null,
        tagIds: Set<UUID>? = null,
    ) = EditEntryCommand(this.entry.id.value, originalText, correctedText, explanation, tagIds)

    private fun givenStoredEntry() {
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns entry
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)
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
        assertThat(result.entry).isEqualTo(updated.captured)
        assertThat(result.tags).containsExactly(grammar)
        assertThat(result.entry.correctedText.value).isEqualTo("I am thirty")
        assertThat(result.entry.updatedAt).isEqualTo(now)
        assertThat(result.entry.explanation).isEqualTo(entry.explanation)
    }

    @Test
    fun givenNullExplanation_whenExecute_thenKeepsIt() {
        // Given
        givenStoredEntry()

        // When
        val result = this.handler.execute(command())

        // Then
        assertThat(result.entry).isSameAs(entry)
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
        assertThat(result.entry.explanation).isNull()
        assertThat(result.entry.isPending).isTrue()
    }

    @Test
    fun givenSameValues_whenExecute_thenDoesNotUpdate() {
        // Given
        givenStoredEntry()

        // When
        val result = this.handler.execute(command(correctedText = "I am 30 years old"))

        // Then
        assertThat(result.entry.updatedAt).isEqualTo(registeredAt)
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

    @Test
    fun givenNullTags_whenExecute_thenKeepsTheEntryTags() {
        // Given
        givenStoredEntry()

        // When
        val result = this.handler.execute(command())

        // Then
        assertThat(result.tags).containsExactly(grammar)
    }

    @Test
    fun givenTags_whenExecute_thenReplacesThemAndUpdates() {
        // Given
        givenStoredEntry()
        every { tagRepository.findAllByIds(owner, setOf(vocabulary.id)) } returns listOf(vocabulary)
        val updated = slot<Entry>()
        every { entryRepository.update(capture(updated)) } just runs

        // When
        val result = this.handler.execute(command(tagIds = setOf(vocabulary.id.value)))

        // Then
        assertThat(updated.captured.tagIds).containsExactly(vocabulary.id)
        assertThat(result.tags).containsExactly(vocabulary)
    }

    @Test
    fun givenEmptyTags_whenExecute_thenRemovesThemAndTheEntryIsPending() {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        val result = this.handler.execute(command(tagIds = emptySet()))

        // Then
        assertThat(result.tags).isEmpty()
        assertThat(result.entry.isPending).isTrue()
    }

    @Test
    fun givenTagsThatDoNotExist_whenExecute_thenFailsWithTagNotFoundWithoutUpdate() {
        // Given
        givenStoredEntry()
        val unknown = TagId.new()
        every { tagRepository.findAllByIds(owner, setOf(unknown)) } returns emptyList()

        // When / Then
        assertThatThrownBy { this.handler.execute(command(tagIds = setOf(unknown.value))) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.TAG_NOT_FOUND.code)
                assertThat(it.details).containsEntry("tagIds", listOf(unknown.value.toString()))
            }
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @Test
    fun givenMissingEntryAndUnknownTags_whenExecute_thenFailsWithEntryNotFoundFirst() {
        // Given
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns null

        // When / Then
        assertThatThrownBy { this.handler.execute(command(tagIds = setOf(UUID.randomUUID()))) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.ENTRY_NOT_FOUND.code)
            }
        verify(exactly = 0) { tagRepository.findAllByIds(any(), any()) }
    }
}
