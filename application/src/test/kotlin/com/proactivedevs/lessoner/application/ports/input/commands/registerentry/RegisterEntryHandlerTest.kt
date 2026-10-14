package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.entry.IdempotentEntry
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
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
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val tagRepository = mockk<TagRepository>()
    private val now = Instant.parse("2026-10-14T10:00:00Z")
    private val handler =
        RegisterEntryHandler(
            this.entryRepository,
            this.classSessionRepository,
            this.currentOwner,
            TaggedEntries(this.tagRepository),
            Clock.fixed(this.now, ZoneOffset.UTC),
        )
    private val owner = OwnerId(UUID.randomUUID())
    private val key = IdempotencyKey(UUID.randomUUID())
    private val command = RegisterEntryCommand(this.key, " I have 30 years ", "I am 30 years old", null)

    init {
        every { classSessionRepository.lockOwner(owner) } just Runs
        every { classSessionRepository.findActive(owner) } returns null
    }

    private fun activeSession() = ClassSession(ClassSessionId.new(), owner, null, null, now.minusSeconds(60))

    private fun tag(name: String) = Tag.create(this.owner, TagName.of(name), TagColor.INDIGO, this.now)

    private fun existing(
        fingerprint: RequestFingerprint,
        tagIds: Set<TagId> = emptySet(),
    ) = IdempotentEntry(
        Entry.register(
            this.owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            tagIds,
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
        assertThat(result.entry.entry).isEqualTo(saved.captured)
        assertThat(result.entry.tags).isEmpty()
        assertThat(result.entry.entry.ownerId).isEqualTo(owner)
        assertThat(result.entry.entry.occurredAt).isEqualTo(now)
        assertThat(result.entry.entry.originalText.value).isEqualTo("I have 30 years")
    }

    @Test
    fun givenActiveSession_whenExecute_thenEntryBelongsToItAfterLockingTheOwner() {
        // Given
        every { currentOwner.get() } returns owner
        val active = activeSession()
        every { classSessionRepository.findActive(owner) } returns active
        val saved = slot<Entry>()
        every { entryRepository.insertIfAbsent(capture(saved), key, any()) } returns true

        // When
        this.handler.execute(this.command)

        // Then
        assertThat(saved.captured.classSessionId).isEqualTo(active.id)
        verifyOrder {
            classSessionRepository.lockOwner(owner)
            classSessionRepository.findActive(owner)
            entryRepository.insertIfAbsent(saved.captured, key, any())
        }
    }

    @Test
    fun givenNoActiveSession_whenExecute_thenEntryHasNoSession() {
        // Given
        every { currentOwner.get() } returns owner
        val saved = slot<Entry>()
        every { entryRepository.insertIfAbsent(capture(saved), key, any()) } returns true

        // When
        this.handler.execute(this.command)

        // Then
        assertThat(saved.captured.classSessionId).isNull()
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
        assertThat(result.entry.entry).isEqualTo(stored.entry)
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

    @Test
    fun givenTags_whenExecute_thenSavesTheEntryWithThemAndReturnsThemByName() {
        // Given
        val vocabulary = tag("Vocabulario")
        val grammar = tag("Gramática")
        every { currentOwner.get() } returns owner
        every { tagRepository.findAllByIds(owner, setOf(vocabulary.id, grammar.id)) } returns
            listOf(vocabulary, grammar)
        val saved = slot<Entry>()
        every { entryRepository.insertIfAbsent(capture(saved), key, any()) } returns true

        // When
        val result = this.handler.execute(command.copy(tagIds = setOf(vocabulary.id.value, grammar.id.value)))

        // Then
        assertThat(saved.captured.tagIds).containsExactlyInAnyOrder(vocabulary.id, grammar.id)
        assertThat(result.entry.tags).containsExactly(grammar, vocabulary)
    }

    @Test
    fun givenTagsThatDoNotExist_whenExecute_thenFailsWithTagNotFoundWithoutInserting() {
        // Given
        val known = tag("Gramática")
        val unknown = TagId.new()
        every { currentOwner.get() } returns owner
        every { tagRepository.findAllByIds(owner, setOf(known.id, unknown)) } returns listOf(known)

        // When / Then
        assertThatThrownBy { this.handler.execute(command.copy(tagIds = setOf(known.id.value, unknown.value))) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.TAG_NOT_FOUND.code)
                assertThat(it.details).containsEntry("tagIds", listOf(unknown.value.toString()))
            }
        verify(exactly = 0) { entryRepository.insertIfAbsent(any(), any(), any()) }
    }

    @Test
    fun givenReplayWithTags_whenExecute_thenReturnsTheTagsOfTheStoredEntry() {
        // Given
        val grammar = tag("Gramática")
        every { currentOwner.get() } returns owner
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)
        every { entryRepository.insertIfAbsent(any(), key, any()) } returns false
        val fingerprint =
            RequestFingerprint.of("I have 30 years", "I am 30 years old", null, grammar.id.value.toString())
        every { entryRepository.findByIdempotencyKey(owner, key) } returns existing(fingerprint, setOf(grammar.id))

        // When
        val result = this.handler.execute(command.copy(tagIds = setOf(grammar.id.value)))

        // Then
        assertThat(result.replayed).isTrue()
        assertThat(result.entry.tags).containsExactly(grammar)
    }
}
