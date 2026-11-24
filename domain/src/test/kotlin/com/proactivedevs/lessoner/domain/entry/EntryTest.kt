package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.util.UUID

class EntryTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:15:30.123456789Z")

    private val grammar = TagId.new()
    private val vocabulary = TagId.new()

    private fun register(
        explanation: Explanation? = null,
        original: String = "I have 30 years",
        tagIds: Set<TagId> = setOf(grammar),
        classSession: ClassSession? = null,
        requested: ClassSessionRequest = ClassSessionRequest.Unspecified,
        type: EntryType = EntryType.ERROR,
    ) = Entry.register(
        owner,
        EntryText.of(original),
        EntryText.of("I am 30 years old"),
        explanation,
        tagIds,
        classSession,
        now,
        requested,
        type,
    )

    private fun fingerprint(
        explanation: Explanation? = null,
        original: String = "I have 30 years",
        tagIds: Set<TagId> = setOf(grammar),
        requested: ClassSessionRequest = ClassSessionRequest.Unspecified,
        type: EntryType = EntryType.ERROR,
    ) = Entry.fingerprintOf(
        EntryText.of(original),
        EntryText.of("I am 30 years old"),
        explanation,
        tagIds,
        requested,
        type,
    )

    private fun session(
        ownerId: OwnerId = owner,
        endedAt: Instant? = null,
    ) = ClassSession(ClassSessionId.new(), ownerId, null, null, now.minusSeconds(3600), endedAt)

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
    fun givenActiveSession_whenRegister_thenEntryBelongsToIt() {
        val active = session()

        assertThat(register(classSession = active).classSessionId).isEqualTo(active.id)
    }

    @Test
    fun givenNoSession_whenRegister_thenEntryHasNoSession() {
        assertThat(register().classSessionId).isNull()
    }

    @Test
    fun givenFinishedSession_whenRegister_thenEntryBelongsToItWithTheRegistrationDate() {
        val finished = session(endedAt = now.minusSeconds(60))

        val entry = register(classSession = finished, requested = ClassSessionRequest.Of(finished.id))

        assertThat(entry.classSessionId).isEqualTo(finished.id)
        assertThat(entry.occurredAt).isEqualTo(Instant.parse("2026-10-14T10:15:30.123456Z"))
    }

    @Test
    fun givenSessionOfAnotherOwner_whenRegister_thenFails() {
        assertThrows<IllegalArgumentException> {
            register(classSession = session(ownerId = OwnerId(UUID.randomUUID())))
        }
    }

    @Test
    fun givenRequestedSessionThatIsNotTheResolvedOne_whenRegister_thenFails() {
        assertThrows<IllegalArgumentException> {
            register(classSession = session(), requested = ClassSessionRequest.Of(ClassSessionId.new()))
        }
    }

    @Test
    fun givenRequestedSessionWithoutResolvedOne_whenRegister_thenFails() {
        assertThrows<IllegalArgumentException> {
            register(requested = ClassSessionRequest.Of(ClassSessionId.new()))
        }
    }

    @Test
    fun givenNoClassRequested_whenFingerprint_thenDiffersFromUnspecified() {
        assertThat(fingerprint(requested = ClassSessionRequest.NoClass)).isNotEqualTo(fingerprint())
    }

    @Test
    fun givenUnspecifiedClass_whenFingerprint_thenSameAsBeforeChoosingTheClass() {
        assertThat(fingerprint(tagIds = emptySet()))
            .isEqualTo(RequestFingerprint.of("I have 30 years", "I am 30 years old", null))
        assertThat(fingerprint())
            .isEqualTo(RequestFingerprint.of("I have 30 years", "I am 30 years old", null, grammar.value.toString()))
    }

    @Test
    fun givenOtherClasses_whenFingerprint_thenDiffer() {
        val one = ClassSessionRequest.Of(ClassSessionId.new())
        val other = ClassSessionRequest.Of(ClassSessionId.new())

        assertThat(fingerprint(requested = one)).isEqualTo(fingerprint(requested = one))
        assertThat(fingerprint(requested = one)).isNotEqualTo(fingerprint(requested = other))
        assertThat(fingerprint(requested = one)).isNotEqualTo(fingerprint())
    }

    @Test
    fun givenEntryInSession_whenEdit_thenKeepsSession() {
        val entry = register(classSession = session())

        assertThat(entry.edit(EntryEdit(correctedText = text("other")), later).classSessionId)
            .isEqualTo(entry.classSessionId)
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
    fun givenNoTags_whenRegister_thenIsPending() {
        assertThat(register(Explanation.of("x"), tagIds = emptySet()).isPending).isTrue()
    }

    @Test
    fun givenNoExplanationAndNoTags_whenRegister_thenIsPending() {
        assertThat(register(tagIds = emptySet()).isPending).isTrue()
    }

    @Test
    fun givenExplanation_whenRegister_thenIsNotPending() {
        assertThat(register(Explanation.of("Age goes with to be")).isPending).isFalse()
    }

    @Test
    fun givenSameContentWithOtherSpacing_whenFingerprint_thenEqual() {
        assertThat(fingerprint(original = "  I have 30 years ")).isEqualTo(fingerprint())
    }

    @Test
    fun givenOtherExplanation_whenFingerprint_thenDiffers() {
        assertThat(fingerprint(Explanation.of("x"))).isNotEqualTo(fingerprint())
    }

    @Test
    fun givenTagsInAnotherOrder_whenFingerprint_thenEqual() {
        assertThat(fingerprint(tagIds = linkedSetOf(grammar, vocabulary)))
            .isEqualTo(fingerprint(tagIds = linkedSetOf(vocabulary, grammar)))
    }

    @Test
    fun givenOtherTags_whenFingerprint_thenDiffers() {
        assertThat(fingerprint(tagIds = setOf(grammar))).isNotEqualTo(fingerprint(tagIds = setOf(vocabulary)))
    }

    @Test
    fun givenNoTags_whenFingerprint_thenSameAsContentWithoutTags() {
        assertThat(fingerprint(tagIds = emptySet()))
            .isEqualTo(RequestFingerprint.of("I have 30 years", "I am 30 years old", null))
    }

    private val later = Instant.parse("2026-10-15T08:00:00.987654321Z")
    private val laterTruncated = Instant.parse("2026-10-15T08:00:00.987654Z")

    private fun text(raw: String) = EntryText.of(raw)

    @Test
    fun givenCorrectedText_whenEdit_thenOnlyThatTextAndUpdatedAtChange() {
        val entry = register(Explanation.of("x"))

        val edited = entry.edit(EntryEdit(correctedText = text("I am thirty")), later)

        assertThat(edited.correctedText).isEqualTo(text("I am thirty"))
        assertThat(edited.originalText).isEqualTo(entry.originalText)
        assertThat(edited.explanation).isEqualTo(entry.explanation)
        assertThat(edited.updatedAt).isEqualTo(laterTruncated)
    }

    @Test
    fun givenEveryField_whenEdit_thenAllChange() {
        val edited =
            register().edit(
                EntryEdit(text("a"), text("b"), ExplanationEdit.Replace(Explanation.of("c"))),
                later,
            )

        assertThat(edited.originalText).isEqualTo(text("a"))
        assertThat(edited.correctedText).isEqualTo(text("b"))
        assertThat(edited.explanation).isEqualTo(Explanation.of("c"))
    }

    @Test
    fun givenPendingEntry_whenCompleteExplanation_thenNotPending() {
        val edited = register().edit(EntryEdit(explanation = ExplanationEdit.Replace(Explanation.of("x"))), later)

        assertThat(edited.isPending).isFalse()
    }

    @Test
    fun givenCompleteEntry_whenRemoveExplanation_thenPendingAgain() {
        val edited = register(Explanation.of("x")).edit(EntryEdit(explanation = ExplanationEdit.Replace(null)), later)

        assertThat(edited.explanation).isNull()
        assertThat(edited.isPending).isTrue()
    }

    @Test
    fun givenPendingEntry_whenEditOnlyText_thenStillPending() {
        assertThat(register().edit(EntryEdit(correctedText = text("other")), later).isPending).isTrue()
    }

    @Test
    fun givenNoChanges_whenEdit_thenSameEntry() {
        val entry = register(Explanation.of("x"))

        assertThat(entry.edit(EntryEdit(), later)).isSameAs(entry)
    }

    @Test
    fun givenSameValues_whenEdit_thenSameEntryAndUpdatedAt() {
        val entry = register(Explanation.of("x"))
        val sameValues =
            EntryEdit(entry.originalText, entry.correctedText, ExplanationEdit.Replace(entry.explanation))

        val edited = entry.edit(sameValues, later)

        assertThat(edited).isSameAs(entry)
        assertThat(edited.updatedAt).isEqualTo(entry.updatedAt)
    }

    @Test
    fun givenEdit_whenEdit_thenIdentityAndDatesStay() {
        val entry = register()

        val edited = entry.edit(EntryEdit(correctedText = text("other")), later)

        assertThat(edited.id).isEqualTo(entry.id)
        assertThat(edited.ownerId).isEqualTo(entry.ownerId)
        assertThat(edited.occurredAt).isEqualTo(entry.occurredAt)
        assertThat(edited.createdAt).isEqualTo(entry.createdAt)
    }

    @Test
    fun givenNullTags_whenEdit_thenTagsStay() {
        val entry = register(Explanation.of("x"))

        assertThat(entry.edit(EntryEdit(correctedText = text("other")), later).tagIds).isEqualTo(entry.tagIds)
    }

    @Test
    fun givenEmptyTags_whenEdit_thenRemovesAllAndPending() {
        val edited = register(Explanation.of("x")).edit(EntryEdit(tagIds = emptySet()), later)

        assertThat(edited.tagIds).isEmpty()
        assertThat(edited.isPending).isTrue()
        assertThat(edited.updatedAt).isEqualTo(laterTruncated)
    }

    @Test
    fun givenTags_whenEdit_thenReplacesThem() {
        val edited = register(Explanation.of("x")).edit(EntryEdit(tagIds = setOf(vocabulary)), later)

        assertThat(edited.tagIds).containsExactly(vocabulary)
    }

    @Test
    fun givenPendingWithoutTags_whenEditTags_thenNotPending() {
        val edited = register(Explanation.of("x"), tagIds = emptySet()).edit(EntryEdit(tagIds = setOf(grammar)), later)

        assertThat(edited.isPending).isFalse()
    }

    @Test
    fun givenSameTagsInAnotherOrder_whenEdit_thenSameEntry() {
        val entry = register(Explanation.of("x"), tagIds = linkedSetOf(grammar, vocabulary))

        val edited = entry.edit(EntryEdit(tagIds = linkedSetOf(vocabulary, grammar)), later)

        assertThat(edited).isSameAs(entry)
    }

    @Test
    fun givenAnotherSession_whenEditMoveTo_thenClassAndUpdatedAtChangeButNotTheDates() {
        val entry = register(classSession = session())
        val target = ClassSessionId.new()

        val moved = entry.edit(EntryEdit(classSession = ClassSessionChange.MoveTo(target)), later)

        assertThat(moved.classSessionId).isEqualTo(target)
        assertThat(moved.updatedAt).isEqualTo(laterTruncated)
        assertThat(moved.occurredAt).isEqualTo(entry.occurredAt)
        assertThat(moved.createdAt).isEqualTo(entry.createdAt)
    }

    @Test
    fun givenNoSession_whenEditMoveToNull_thenRemovesTheSession() {
        val entry = register(classSession = session())

        assertThat(entry.edit(EntryEdit(classSession = ClassSessionChange.MoveTo(null)), later).classSessionId)
            .isNull()
    }

    @Test
    fun givenEntryWithoutSession_whenEditMoveTo_thenAssignsIt() {
        val target = ClassSessionId.new()

        val moved = register().edit(EntryEdit(classSession = ClassSessionChange.MoveTo(target)), later)

        assertThat(moved.classSessionId).isEqualTo(target)
    }

    @Test
    fun givenSameSession_whenEditMoveTo_thenSameEntry() {
        val entry = register(classSession = session())

        val edited = entry.edit(EntryEdit(classSession = ClassSessionChange.MoveTo(entry.classSessionId)), later)

        assertThat(edited).isSameAs(entry)
    }

    @Test
    fun givenNoSessionAndNoTarget_whenEditMoveToNull_thenSameEntry() {
        val entry = register()

        assertThat(entry.edit(EntryEdit(classSession = ClassSessionChange.MoveTo(null)), later)).isSameAs(entry)
    }

    @Test
    fun givenActiveSession_whenEnsureClassChangeAllowedToAnotherClass_thenFailsWithTheActiveSession() {
        val active = session()
        val entry = register(classSession = session(endedAt = now))

        listOf(ClassSessionId.new(), active.id, null).forEach { target ->
            val failure = assertThrows<FunctionalException> { entry.ensureClassChangeAllowed(target, active) }
            assertThat(failure.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE.code)
            assertThat(failure.details).containsKey("activeSession")
        }
    }

    @Test
    fun givenActiveSession_whenEnsureClassChangeAllowedToTheCurrentClass_thenDoesNotFail() {
        val active = session()
        val entry = register(classSession = active)

        entry.ensureClassChangeAllowed(active.id, active)
        register().ensureClassChangeAllowed(null, active)
    }

    @Test
    fun givenNoActiveSession_whenEnsureClassChangeAllowed_thenAnyChangeIsAllowed() {
        val entry = register(classSession = session())

        entry.ensureClassChangeAllowed(null, null)
        entry.ensureClassChangeAllowed(ClassSessionId.new(), null)
    }

    @Test
    fun givenNoType_whenRegister_thenItIsAnError() {
        assertThat(register().type).isEqualTo(EntryType.ERROR)
    }

    @Test
    fun givenImprovement_whenRegister_thenItIsAnImprovementAndPendingLikeAnError() {
        val entry = register(type = EntryType.IMPROVEMENT)

        assertThat(entry.type).isEqualTo(EntryType.IMPROVEMENT)
        assertThat(entry.isPending).isEqualTo(register().isPending)
    }

    @Test
    fun givenAnotherType_whenEdit_thenTypeAndUpdatedAtChangeAndNothingElse() {
        val entry = register(Explanation.of("x"))

        val edited = entry.edit(EntryEdit(type = EntryType.IMPROVEMENT), later)

        assertThat(edited.type).isEqualTo(EntryType.IMPROVEMENT)
        assertThat(edited.updatedAt).isEqualTo(laterTruncated)
        assertThat(edited.originalText).isEqualTo(entry.originalText)
        assertThat(edited.correctedText).isEqualTo(entry.correctedText)
        assertThat(edited.explanation).isEqualTo(entry.explanation)
        assertThat(edited.tagIds).isEqualTo(entry.tagIds)
        assertThat(edited.classSessionId).isEqualTo(entry.classSessionId)
        assertThat(edited.occurredAt).isEqualTo(entry.occurredAt)
    }

    @Test
    fun givenSameOrNoType_whenEdit_thenSameEntry() {
        val entry = register(type = EntryType.IMPROVEMENT)

        assertThat(entry.edit(EntryEdit(type = EntryType.IMPROVEMENT), later)).isSameAs(entry)
        assertThat(entry.edit(EntryEdit(type = null), later)).isSameAs(entry)
    }

    @Test
    fun givenOtherEdit_whenEdit_thenTypeIsKept() {
        val edited = register(type = EntryType.IMPROVEMENT).edit(EntryEdit(correctedText = text("other")), later)

        assertThat(edited.type).isEqualTo(EntryType.IMPROVEMENT)
    }

    @Test
    fun givenErrorOrNoType_whenFingerprint_thenSame() {
        assertThat(fingerprint(type = EntryType.ERROR)).isEqualTo(fingerprint())
    }

    @Test
    fun givenImprovement_whenFingerprint_thenDiffers() {
        assertThat(fingerprint(type = EntryType.IMPROVEMENT)).isNotEqualTo(fingerprint())
    }

    @Test
    fun givenAnErrorContent_whenFingerprint_thenItMatchesTheOneBeforeTheType() {
        val before = RequestFingerprint.of("I have 30 years", "I am 30 years old", null, grammar.value.toString())

        assertThat(fingerprint()).isEqualTo(before)
    }
}
