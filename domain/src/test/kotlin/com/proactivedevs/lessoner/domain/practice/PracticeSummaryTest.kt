package com.proactivedevs.lessoner.domain.practice

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class PracticeSummaryTest {
    private val somethingDue = ReviewCounts(total = 30, new = 6, recall = 12, mastered = 9)
    private val upToDate = ReviewCounts(total = 8, new = 0, recall = 0, mastered = 2)
    private val nextReview = NextReview(LocalDate.of(2026, 12, 17), 5)
    private val test = PracticeTestProgress(PracticeTestId(UUID.randomUUID()), 7, 20)

    private fun summary(
        counts: ReviewCounts,
        classes: Int,
        classInProgress: Boolean = false,
    ) = PracticeSummary.of(counts, classes, classInProgress, nextReview, test)

    @Test
    fun givenTwoClassesAndSomethingDue_whenOf_thenItIsTimeToReview() {
        assertThat(summary(somethingDue, classes = 2).reminder).isTrue()
    }

    @Test
    fun givenOneClass_whenOf_thenItIsNotTimeToReview() {
        assertThat(summary(somethingDue, classes = 1).reminder).isFalse()
    }

    @Test
    fun givenNothingDue_whenOf_thenItIsNotTimeToReview() {
        assertThat(summary(upToDate, classes = 3).reminder).isFalse()
    }

    @Test
    fun givenAClassInProgress_whenOf_thenItIsNotTimeToReview() {
        val summary = summary(somethingDue, classes = 2, classInProgress = true)

        assertThat(summary.finishedClassesSinceLastPractice).isEqualTo(2)
        assertThat(summary.reminder).isFalse()
    }

    @Test
    fun givenSomethingDue_whenOf_thenThereIsNoNextReview() {
        assertThat(summary(somethingDue, classes = 0).nextReview).isNull()
    }

    @Test
    fun givenUpToDate_whenOf_thenKeepsTheNextReview() {
        assertThat(summary(upToDate, classes = 0).nextReview).isEqualTo(nextReview)
    }

    @Test
    fun givenNoEntries_whenOf_thenThereIsNoNextReview() {
        assertThat(summary(ReviewCounts(0, 0, 0, 0), classes = 0).nextReview).isNull()
    }

    @Test
    fun givenATestInProgress_whenOf_thenKeepsIt() {
        assertThat(summary(somethingDue, classes = 0).inProgressTest).isEqualTo(test)
    }

    @Test
    fun givenAnAnswerAndAnEntry_whenPracticeSince_thenItIsTheAnswer() {
        val answered = Instant.parse("2026-12-14T10:00:00Z")
        val entry = Instant.parse("2026-12-01T10:00:00Z")

        assertThat(PracticeSummary.practiceSince(answered, entry)).isEqualTo(answered)
    }

    @Test
    fun givenNoAnswer_whenPracticeSince_thenItIsTheFirstEntry() {
        val entry = Instant.parse("2026-12-01T10:00:00Z")

        assertThat(PracticeSummary.practiceSince(null, entry)).isEqualTo(entry)
    }

    @Test
    fun givenNeither_whenPracticeSince_thenItIsNull() {
        assertThat(PracticeSummary.practiceSince(null, null)).isNull()
    }
}
