package com.proactivedevs.lessoner.domain.practice

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.util.UUID

class PracticeValuesTest {
    private val id = PracticeTestId(UUID.randomUUID())

    @Test
    fun givenMoreAnswersThanQuestions_whenCreatingProgress_thenItIsRejected() {
        assertThatThrownBy { PracticeTestProgress(id, answered = 21, questions = 20) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenNegativeAnswers_whenCreatingProgress_thenItIsRejected() {
        assertThatThrownBy { PracticeTestProgress(id, answered = -1, questions = 20) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenSevenOfTwenty_whenCreatingProgress_thenItKeepsThem() {
        val progress = PracticeTestProgress(id, answered = 7, questions = 20)

        assertThat(progress.answered).isEqualTo(7)
        assertThat(progress.questions).isEqualTo(20)
    }

    @Test
    fun givenNewAndRecall_whenDue_thenItIsTheirSum() {
        assertThat(ReviewCounts(total = 30, new = 6, recall = 12, mastered = 9).due).isEqualTo(18)
    }

    @Test
    fun givenEntriesAndNothingDue_whenIsUpToDate_thenItIsTrue() {
        assertThat(ReviewCounts(total = 5, new = 0, recall = 0, mastered = 1).isUpToDate).isTrue()
    }

    @Test
    fun givenNoEntries_whenIsUpToDate_thenItIsFalse() {
        assertThat(ReviewCounts(0, 0, 0, 0).isUpToDate).isFalse()
    }

    @Test
    fun givenSomethingDue_whenIsUpToDate_thenItIsFalse() {
        assertThat(ReviewCounts(total = 5, new = 1, recall = 0, mastered = 0).isUpToDate).isFalse()
    }
}
