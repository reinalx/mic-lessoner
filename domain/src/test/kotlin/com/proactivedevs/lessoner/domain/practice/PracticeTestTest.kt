package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.NOW
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.OWNER
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.entry
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.UUID
import kotlin.random.Random

class PracticeTestTest {
    private val elapsed = Duration.ofMillis(8_000)
    private val choice = entry("I am agree with you.", "I agree with you.", explanation = null)
    private val gap = entry()
    private val twoGaps = entry("I am living here from 2019.", "I have been living here since 2019.")

    private fun test(
        vararg entries: Entry,
        mode: GapMode = GapMode.CHOICE,
    ) = PracticeTest.prepare(
        OWNER,
        entries.map { QuestionDraft(it, ExerciseFactory.create(it, emptyList(), mode, Random(1))) },
        NOW,
    )

    private fun written(vararg entries: Entry) = test(*entries, mode = GapMode.WRITE)

    private fun PracticeTest.send(
        step: Step,
        vararg response: String,
        number: Int = 1,
        memory: MemoryState? = null,
    ) = answer(this.questions[number - 1].id, step, response.toList(), elapsed, memory, NOW)

    private fun assertFails(
        code: ErrorCode,
        block: () -> Unit,
    ) {
        assertThatThrownBy(block)
            .isInstanceOfSatisfying(FunctionalException::class.java) { assertThat(it.code).isEqualTo(code.code) }
    }

    @Test
    fun givenEntries_whenPrepare_thenItIsInProgressWithACopyOfEach() {
        val test = test(gap, choice)

        assertThat(test.status).isEqualTo(PracticeTestStatus.IN_PROGRESS)
        assertThat(test.totalQuestions).isEqualTo(2)
        assertThat(test.answeredQuestions).isZero()
        assertThat(test.lastAnsweredAt).isNull()
        assertThat(test.currentQuestion?.entryId).isEqualTo(gap.id)
        assertThat(
            test.questions
                .first()
                .snapshot.originalText,
        ).isEqualTo(gap.originalText.value)
    }

    @Test
    fun givenNoEntriesTooManyOrSomeoneElses_whenPrepare_thenItFails() {
        assertThatThrownBy { test() }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { test(*Array(21) { entry() }) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy {
            PracticeTest.prepare(
                OwnerId(UUID.randomUUID()),
                listOf(QuestionDraft(gap, ExerciseFactory.create(gap, emptyList(), GapMode.CHOICE, Random(1)))),
                NOW,
            )
        }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenAChooseQuestion_whenTheCorrectedSentenceIsChosen_thenItIsRight() {
        val result = test(choice, gap).send(Step.CHOOSE, "I agree with you.")

        assertThat(result.outcome).isEqualTo(Outcome.CORRECT)
        assertThat(result.correction).isEqualTo(
            Correction("I agree with you.", emptyList(), listOf("I agree with you."), null),
        )
        assertThat(result.test.answeredQuestions).isEqualTo(1)
        assertThat(result.test.currentQuestion?.entryId).isEqualTo(gap.id)
        assertThat(result.test.numberOf(result.test.currentQuestion!!)).isEqualTo(2)
        assertThat(result.test.lastAnsweredAt).isEqualTo(NOW)
        assertThat(result.memory?.level).isEqualTo(ReviewLevel(2))
        assertThat(
            result.test.questions
                .first()
                .answer
                ?.levelBefore,
        ).isNull()
        assertThat(
            result.test.questions
                .first()
                .answer
                ?.levelAfter
                ?.level,
        ).isEqualTo(ReviewLevel(2))
    }

    @Test
    fun givenAGapWithOptions_whenWhatWasSaidIsPicked_thenItIsWrongWithTheCorrection() {
        val memory = MemoryState.NEW.copy(level = ReviewLevel(2))

        val result = test(gap).send(Step.CHOOSE, "have gone", memory = memory)

        assertThat(result.outcome).isEqualTo(Outcome.WRONG)
        assertThat(result.correction)
            .isEqualTo(
                Correction(gap.correctedText.value, listOf(TextRange(12, 16)), listOf("went"), "Past simple"),
            )
        assertThat(
            result.test.questions
                .single()
                .answer
                ?.levelBefore,
        ).isEqualTo(LevelSnapshot(ReviewLevel(2), false))
        assertThat(result.memory?.level).isEqualTo(ReviewLevel.FIRST)
    }

    @Test
    fun givenAWrittenGap_whenWrittenRight_thenItIsRight() {
        val result = written(gap).send(Step.WRITE, "Went.")

        assertThat(result.outcome).isEqualTo(Outcome.CORRECT)
        assertThat(result.response).containsExactly("Went.")
    }

    @Test
    fun givenAWrittenGap_whenWrittenWrong_thenItCanBeRetriedAndNothingElseChanges() {
        val result = written(gap).send(Step.WRITE, "goed")

        assertThat(result.outcome).isEqualTo(Outcome.RETRY)
        assertThat(result.correction).isNull()
        assertThat(result.memory).isNull()
        assertThat(result.test.answeredQuestions).isZero()
        assertThat(result.test.currentQuestion?.state).isEqualTo(QuestionState.WRITE_FAILED)
        assertThat(result.test.currentQuestion?.writtenAttempt).containsExactly("goed")
    }

    @Test
    fun givenAFailedWriting_whenTheHintIsRight_thenItIsRightWithHintAndTheTimeAddsUp() {
        val failed = written(gap).send(Step.WRITE, "goed").test

        val result =
            failed.answer(failed.questions[0].id, Step.HINT, listOf("went"), Duration.ofMillis(3_000), null, NOW)

        assertThat(result.outcome).isEqualTo(Outcome.CORRECT_WITH_HINT)
        assertThat(
            result.test.questions
                .single()
                .elapsed,
        ).isEqualTo(Duration.ofMillis(11_000))
        assertThat(
            result.test.questions
                .single()
                .answer
                ?.hintUsed,
        ).isTrue()
        assertThat(result.memory?.writingFailureStreak).isEqualTo(1)
    }

    @Test
    fun givenAFailedWriting_whenTheHintIsWrongOrTheSolutionSeen_thenItIsWrong() {
        val failed = written(gap).send(Step.WRITE, "goed").test

        assertThat(failed.send(Step.HINT, "have gone").outcome).isEqualTo(Outcome.WRONG)
        val solution = failed.send(Step.SOLUTION)
        assertThat(solution.outcome).isEqualTo(Outcome.WRONG)
        assertThat(solution.correction?.answer).containsExactly("went")
        assertThat(
            solution.test.questions
                .single()
                .answer
                ?.hintUsed,
        ).isFalse()
    }

    @Test
    fun givenTwoGaps_whenOnlyOneIsRight_thenItIsWrong() {
        assertThat(test(twoGaps).send(Step.CHOOSE, "have been", "from").outcome).isEqualTo(Outcome.WRONG)
        assertThat(written(twoGaps).send(Step.WRITE, "have been", "from").outcome).isEqualTo(Outcome.RETRY)
        assertThat(test(twoGaps).send(Step.CHOOSE, "have been", "since").outcome).isEqualTo(Outcome.CORRECT)
    }

    @Test
    fun givenAStepOrResponseThatDoesNotFit_whenAnswer_thenItIsInvalid() {
        val choosing = test(gap)
        val writing = written(gap)
        val invalid =
            listOf<() -> Any>(
                { choosing.send(Step.WRITE, "went") },
                { choosing.send(Step.HINT, "went") },
                { choosing.send(Step.CHOOSE) },
                { choosing.send(Step.CHOOSE, "went", "went") },
                { choosing.send(Step.CHOOSE, "did go") },
                { writing.send(Step.HINT, "went") },
                { writing.send(Step.SOLUTION) },
                { writing.send(Step.CHOOSE, "went") },
                { writing.send(Step.WRITE) },
                { writing.send(Step.WRITE, "goed").test.send(Step.SOLUTION, "went") },
                { test(choice).send(Step.CHOOSE, "Something else.") },
            )

        invalid.forEach { assertFails(ErrorCode.INVALID_PRACTICE_ANSWER) { it() } }
    }

    @Test
    fun givenAnotherQuestion_whenAnswer_thenItIsNotAvailableOrNotFound() {
        val test = test(gap, choice)

        assertFails(ErrorCode.PRACTICE_QUESTION_UNAVAILABLE) {
            test.send(Step.CHOOSE, "I agree with you.", number = 2)
        }
        assertFails(ErrorCode.PRACTICE_QUESTION_NOT_FOUND) {
            test.answer(PracticeQuestionId.new(), Step.CHOOSE, listOf("went"), elapsed, null, NOW)
        }
    }

    @Test
    fun givenTheLastQuestion_whenAnswered_thenTheTestIsCompletedAndRetryingAnswersTheSame() {
        val first = test(gap).send(Step.CHOOSE, "went")

        assertThat(first.test.status).isEqualTo(PracticeTestStatus.COMPLETED)
        assertThat(first.test.endedAt).isEqualTo(NOW)
        assertThat(first.test.currentQuestion).isNull()

        val again = first.test.send(Step.CHOOSE, "have gone")

        assertThat(again.outcome).isEqualTo(Outcome.CORRECT)
        assertThat(again.response).containsExactly("went")
        assertThat(again.correction).isEqualTo(first.correction)
        assertThat(again.memory).isNull()
        assertThat(again.test).isEqualTo(first.test)
    }

    @Test
    fun givenAFailedWriting_whenWriteIsSentAgain_thenItAnswersTheSavedAttempt() {
        val failed = written(gap).send(Step.WRITE, "goed").test

        val again = failed.send(Step.WRITE, "went")

        assertThat(again.outcome).isEqualTo(Outcome.RETRY)
        assertThat(again.response).containsExactly("goed")
        assertThat(again.test).isEqualTo(failed)
    }

    @Test
    fun givenAFinishedOrAbandonedTest_whenAnUnansweredQuestionIsSent_thenItIsFinished() {
        val abandoned = test(gap, choice).abandon(NOW)
        val failedThenAbandoned = written(gap).send(Step.WRITE, "goed").test.abandon(NOW)

        assertFails(ErrorCode.PRACTICE_TEST_FINISHED) { abandoned.send(Step.CHOOSE, "went") }
        assertFails(ErrorCode.PRACTICE_TEST_FINISHED) { failedThenAbandoned.send(Step.WRITE, "went") }
    }

    @Test
    fun givenATest_whenAbandoned_thenItEndsOnceAndKeepsWhatWasAnswered() {
        val answered = test(gap, choice).send(Step.CHOOSE, "went").test

        val abandoned = answered.abandon(NOW)

        assertThat(abandoned.status).isEqualTo(PracticeTestStatus.ABANDONED)
        assertThat(abandoned.answeredQuestions).isEqualTo(1)
        assertThat(abandoned.abandon(NOW.plusSeconds(60))).isEqualTo(abandoned)
    }

    @Test
    fun givenACompletedTest_whenAbandoned_thenItFails() {
        val completed = test(gap).send(Step.CHOOSE, "went").test

        assertFails(ErrorCode.PRACTICE_TEST_FINISHED) { completed.abandon(NOW) }
    }

    @Test
    fun givenTheCurrentEntry_whenSkipped_thenTheNextIsCurrentAndItNoLongerCounts() {
        val test = test(gap, choice).skip(gap.id, NOW)

        assertThat(test.totalQuestions).isEqualTo(1)
        assertThat(test.currentQuestion?.entryId).isEqualTo(choice.id)
        assertThat(test.numberOf(test.currentQuestion!!)).isEqualTo(1)
        assertFails(ErrorCode.PRACTICE_QUESTION_UNAVAILABLE) { test.send(Step.CHOOSE, "went") }
    }

    @Test
    fun givenAnAnsweredEntry_whenSkipped_thenNothingChanges() {
        val answered = test(gap, choice).send(Step.CHOOSE, "went").test

        assertThat(answered.skip(gap.id, NOW)).isEqualTo(answered)
    }

    @Test
    fun givenTheLastOpenQuestion_whenSkippedAfterSomeAnswers_thenTheTestIsCompleted() {
        val test = test(gap, choice).send(Step.CHOOSE, "went").test.skip(choice.id, NOW)

        assertThat(test.status).isEqualTo(PracticeTestStatus.COMPLETED)
        assertThat(test.totalQuestions).isEqualTo(1)
        assertThat(test.isEmpty).isFalse()
    }

    @Test
    fun givenNothingAnswered_whenEveryQuestionIsSkipped_thenTheTestIsEmpty() {
        val test = test(gap).skip(gap.id, NOW)

        assertThat(test.isEmpty).isTrue()
        assertThat(test.status).isEqualTo(PracticeTestStatus.IN_PROGRESS)
    }

    @Test
    fun givenAFinishedTest_whenSkipped_thenNothingChanges() {
        val abandoned = test(gap, choice).abandon(NOW)

        assertThat(abandoned.skip(gap.id, NOW)).isEqualTo(abandoned)
    }
}
