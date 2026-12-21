package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.practice.PracticeInvalidation
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.Called
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class EditEntryHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val tagRepository = mockk<TagRepository>()
    private val practiceInvalidation = mockk<PracticeInvalidation>(relaxed = true)
    private val registeredAt = Instant.parse("2026-10-14T10:00:00Z")
    private val now = Instant.parse("2026-10-15T09:00:00Z")
    private val handler =
        EditEntryHandler(
            this.entryRepository,
            this.classSessionRepository,
            this.currentOwner,
            TaggedEntries(this.tagRepository),
            this.practiceInvalidation,
            Clock.fixed(this.now, ZoneOffset.UTC),
        )
    private val owner = OwnerId(UUID.randomUUID())
    private val grammar = Tag.create(this.owner, TagName.of("Gramática"), this.registeredAt)
    private val vocabulary = Tag.create(this.owner, TagName.of("Vocabulario"), this.registeredAt)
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
        classSession: ClassSessionRequest = ClassSessionRequest.Unspecified,
        type: EntryType? = null,
    ) = EditEntryCommand(this.entry.id.value, originalText, correctedText, explanation, tagIds, classSession, type)

    private fun placedIn(session: ClassSession) =
        Entry.restore(
            entry.id,
            owner,
            entry.type,
            entry.originalText,
            entry.correctedText,
            entry.explanation,
            entry.tagIds,
            session.id,
            entry.occurredAt,
            entry.createdAt,
            entry.updatedAt,
        )

    private fun session(endedAt: Instant? = registeredAt) =
        ClassSession(ClassSessionId.new(), owner, null, null, registeredAt.minusSeconds(3600), endedAt)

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

    @Test
    fun givenNoClassSession_whenExecute_thenDoesNotLockNorLookUpClasses() {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        this.handler.execute(command(correctedText = "x"))

        // Then
        verify { classSessionRepository wasNot Called }
    }

    @Test
    fun givenAnotherClass_whenExecute_thenLocksBeforeReadingTheEntryAndMovesIt() {
        // Given
        givenStoredEntry()
        val target = session()
        every { classSessionRepository.lockOwner(owner) } just Runs
        every { classSessionRepository.findActive(owner) } returns null
        every { classSessionRepository.findById(owner, target.id) } returns target
        val updated = slot<Entry>()
        every { entryRepository.update(capture(updated)) } just runs

        // When
        val result = this.handler.execute(command(classSession = ClassSessionRequest.Of(target.id)))

        // Then
        assertThat(result.entry.classSessionId).isEqualTo(target.id)
        assertThat(updated.captured.classSessionId).isEqualTo(target.id)
        assertThat(updated.captured.updatedAt).isEqualTo(now)
        assertThat(updated.captured.occurredAt).isEqualTo(registeredAt)
        verifyOrder {
            classSessionRepository.lockOwner(owner)
            entryRepository.findForUpdate(owner, entry.id)
            classSessionRepository.findActive(owner)
            classSessionRepository.findById(owner, target.id)
            entryRepository.update(updated.captured)
        }
    }

    @Test
    fun givenNoClass_whenExecute_thenRemovesTheClassOfTheEntry() {
        // Given
        val inClass = session()
        val placed = placedIn(inClass)
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns placed
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)
        every { classSessionRepository.lockOwner(owner) } just Runs
        every { classSessionRepository.findActive(owner) } returns null
        val updated = slot<Entry>()
        every { entryRepository.update(capture(updated)) } just runs

        // When
        this.handler.execute(command(classSession = ClassSessionRequest.NoClass))

        // Then
        assertThat(updated.captured.classSessionId).isNull()
        verify(exactly = 0) { classSessionRepository.findById(any(), any()) }
    }

    @Test
    fun givenTheClassTheEntryAlreadyHas_whenExecute_thenDoesNotLookUpClassesNorUpdate() {
        // Given
        val inClass = session()
        val placed = placedIn(inClass)
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns placed
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)
        every { classSessionRepository.lockOwner(owner) } just Runs

        // When
        val result = this.handler.execute(command(classSession = ClassSessionRequest.Of(inClass.id)))

        // Then
        assertThat(result.entry).isSameAs(placed)
        verify(exactly = 0) { classSessionRepository.findActive(any()) }
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    private fun givenActiveSession(stored: Entry): ClassSession {
        val active = session(endedAt = null)
        every { currentOwner.get() } returns owner
        every { entryRepository.findForUpdate(owner, entry.id) } returns stored
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)
        every { classSessionRepository.lockOwner(owner) } just Runs
        every { classSessionRepository.findActive(owner) } returns active
        return active
    }

    private fun assertAlreadyActive(request: ClassSessionRequest) {
        assertThatThrownBy { this.handler.execute(command(classSession = request)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE.code)
                assertThat(it.details).containsKey("activeSession")
            }
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @Test
    fun givenActiveSession_whenExecuteMovesTheEntryToAnotherClass_thenFailsWithAlreadyActive() {
        givenActiveSession(placedIn(session()))

        assertAlreadyActive(ClassSessionRequest.Of(ClassSessionId.new()))
    }

    @Test
    fun givenActiveSession_whenExecuteTakesTheEntryOutOfItsClass_thenFailsWithAlreadyActive() {
        givenActiveSession(placedIn(session()))

        assertAlreadyActive(ClassSessionRequest.NoClass)
    }

    @Test
    fun givenActiveSession_whenExecutePutsAClasslessEntryInIt_thenFailsWithAlreadyActive() {
        val active = givenActiveSession(entry)

        assertAlreadyActive(ClassSessionRequest.Of(active.id))
    }

    @Test
    fun givenActiveSession_whenExecuteEditsOnlyTheText_thenUpdates() {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        val result = this.handler.execute(command(correctedText = "I am thirty"))

        // Then
        assertThat(result.entry.correctedText.value).isEqualTo("I am thirty")
        verify { classSessionRepository wasNot Called }
    }

    @Test
    fun givenTargetThatIsNotTheOwners_whenExecuteWithOtherFields_thenFailsWithClassSessionNotFoundWithoutUpdate() {
        // Given
        givenStoredEntry()
        val unknown = ClassSessionId.new()
        every { classSessionRepository.lockOwner(owner) } just Runs
        every { classSessionRepository.findActive(owner) } returns null
        every { classSessionRepository.findById(owner, unknown) } returns null

        // When / Then
        assertThatThrownBy {
            this.handler.execute(command(explanation = "new", classSession = ClassSessionRequest.Of(unknown)))
        }.isInstanceOfSatisfying(FunctionalException::class.java) {
            assertThat(it.code).isEqualTo(ErrorCode.CLASS_SESSION_NOT_FOUND.code)
        }
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @Test
    fun givenMissingEntryAndClass_whenExecute_thenFailsWithEntryNotFoundFirst() {
        // Given
        every { currentOwner.get() } returns owner
        every { classSessionRepository.lockOwner(owner) } just Runs
        every { entryRepository.findForUpdate(owner, entry.id) } returns null

        // When / Then
        assertThatThrownBy {
            this.handler.execute(command(classSession = ClassSessionRequest.Of(ClassSessionId.new())))
        }.isInstanceOfSatisfying(FunctionalException::class.java) {
            assertThat(it.code).isEqualTo(ErrorCode.ENTRY_NOT_FOUND.code)
        }
        verify(exactly = 0) { classSessionRepository.findActive(any()) }
    }

    @Test
    fun givenOnlyType_whenExecute_thenUpdatesTheTypeWithoutLockingOrLookingForTheActiveClass() {
        // Given
        givenStoredEntry()
        val updated = slot<Entry>()
        every { entryRepository.update(capture(updated)) } just runs

        // When
        val result = this.handler.execute(command(type = EntryType.IMPROVEMENT))

        // Then
        assertThat(result.entry.type).isEqualTo(EntryType.IMPROVEMENT)
        assertThat(updated.captured).isEqualTo(result.entry)
        verify(exactly = 0) { classSessionRepository.lockOwner(any()) }
        verify(exactly = 0) { classSessionRepository.findActive(any()) }
    }

    @Test
    fun givenNoType_whenExecute_thenKeepsTheType() {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        val result = this.handler.execute(command(correctedText = "I am thirty"))

        // Then
        assertThat(result.entry.type).isEqualTo(EntryType.ERROR)
    }

    @Test
    fun givenDeletedTagTheEntryAlreadyHas_whenExecuteKeepingIt_thenSaves() {
        // Given
        val deleted = grammar.delete(now)
        givenStoredEntry()
        every { tagRepository.findAllByIds(owner, setOf(grammar.id, vocabulary.id)) } returns
            listOf(deleted, vocabulary)
        every { entryRepository.update(any()) } just runs

        // When
        val result = this.handler.execute(command(tagIds = setOf(grammar.id.value, vocabulary.id.value)))

        // Then
        assertThat(result.tags).containsExactly(deleted, vocabulary)
        verify { entryRepository.update(any()) }
    }

    @Test
    fun givenDeletedTagTheEntryDoesNotHave_whenExecuteAddingIt_thenFailsWithoutUpdate() {
        // Given
        val deleted = vocabulary.delete(now)
        givenStoredEntry()
        every { tagRepository.findAllByIds(owner, setOf(vocabulary.id)) } returns listOf(deleted)

        // When / Then
        assertThatThrownBy { this.handler.execute(command(tagIds = setOf(vocabulary.id.value))) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.TAG_NOT_FOUND.code)
            }
        verify(exactly = 0) { entryRepository.update(any()) }
    }

    @ParameterizedTest
    @CsvSource("I has 30 years,", ",I am thirty years old")
    fun givenANewSentence_whenExecute_thenLocksThePracticeFirstAndForgetsTheReviews(
        originalText: String?,
        correctedText: String?,
    ) {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        this.handler.execute(command(originalText = originalText, correctedText = correctedText))

        // Then
        verifyOrder {
            practiceInvalidation.lock(owner)
            entryRepository.findForUpdate(owner, entry.id)
            entryRepository.update(any())
            practiceInvalidation.forget(owner, entry.id)
        }
    }

    @Test
    fun givenOtherChanges_whenExecute_thenTheReviewsAreNotTouched() {
        // Given
        givenStoredEntry()
        every { entryRepository.update(any()) } just runs

        // When
        this.handler.execute(command(explanation = "Another one", type = EntryType.IMPROVEMENT))
        this.handler.execute(command(originalText = entry.originalText.value))

        // Then
        verify(exactly = 0) { practiceInvalidation.forget(any(), any()) }
        verify(exactly = 0) { practiceInvalidation.skip(any(), any()) }
    }
}
