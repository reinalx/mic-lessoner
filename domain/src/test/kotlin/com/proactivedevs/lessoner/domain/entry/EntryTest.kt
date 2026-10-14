package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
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
        activeSession: ClassSession? = null,
    ) = Entry.register(
        owner,
        EntryText.of(original),
        EntryText.of("I am 30 years old"),
        explanation,
        tagIds,
        activeSession,
        now,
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

        assertThat(register(activeSession = active).classSessionId).isEqualTo(active.id)
    }

    @Test
    fun givenNoActiveSession_whenRegister_thenEntryHasNoSession() {
        assertThat(register().classSessionId).isNull()
    }

    @Test
    fun givenFinishedSession_whenRegister_thenFails() {
        assertThrows<IllegalArgumentException> { register(activeSession = session(endedAt = now)) }
    }

    @Test
    fun givenSessionOfAnotherOwner_whenRegister_thenFails() {
        assertThrows<IllegalArgumentException> {
            register(activeSession = session(ownerId = OwnerId(UUID.randomUUID())))
        }
    }

    @Test
    fun givenSession_whenFingerprint_thenSameAsWithoutSession() {
        assertThat(register(activeSession = session()).registrationFingerprint())
            .isEqualTo(register().registrationFingerprint())
    }

    @Test
    fun givenEntryInSession_whenEdit_thenKeepsSession() {
        val entry = register(activeSession = session())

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
        assertThat(register(original = "  I have 30 years ").registrationFingerprint())
            .isEqualTo(register().registrationFingerprint())
    }

    @Test
    fun givenOtherExplanation_whenFingerprint_thenDiffers() {
        assertThat(register(Explanation.of("x")).registrationFingerprint())
            .isNotEqualTo(register().registrationFingerprint())
    }

    @Test
    fun givenTagsInAnotherOrder_whenFingerprint_thenEqual() {
        val one = register(tagIds = linkedSetOf(grammar, vocabulary))
        val other = register(tagIds = linkedSetOf(vocabulary, grammar))

        assertThat(one.registrationFingerprint()).isEqualTo(other.registrationFingerprint())
    }

    @Test
    fun givenOtherTags_whenFingerprint_thenDiffers() {
        assertThat(register(tagIds = setOf(grammar)).registrationFingerprint())
            .isNotEqualTo(register(tagIds = setOf(vocabulary)).registrationFingerprint())
    }

    @Test
    fun givenNoTags_whenFingerprint_thenSameAsContentWithoutTags() {
        assertThat(register(tagIds = emptySet()).registrationFingerprint())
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
}
