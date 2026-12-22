package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.NOW
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.OWNER
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.entry
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import kotlin.random.Random

class PracticeTestResultTest {
    private val gap = entry()
    private val twoGaps = entry("I am living here from 2019.", "I have been living here since 2019.")
    private val choice = entry("I am agree with you.", "I agree with you.")

    private fun test(
        size: Int,
        mode: GapMode = GapMode.CHOICE,
        entry: (Int) -> Entry = { gap },
    ) = PracticeTest.prepare(
        OWNER,
        (0 until size).map {
            val source = entry(it)
            QuestionDraft(source, ExerciseFactory.create(source, emptyList(), mode, Random(1)))
        },
        NOW,
    )

    private fun PracticeTest.send(
        number: Int,
        step: Step,
        response: List<String>,
        memory: MemoryState? = null,
        millis: Long = 1_000,
    ) = answer(this.questions[number - 1].id, step, response, Duration.ofMillis(millis), memory, NOW).test

    private fun PracticeTest.respond(
        number: Int,
        grade: Grade,
        memory: MemoryState? = null,
        millis: Long = 1_000,
    ): PracticeTest {
        val exercise = this.questions[number - 1].exercise as Exercise.FillGap
        val right = exercise.gaps.map { it.answer }
        val wrong = exercise.gaps.map { gap -> gap.options.first { it != gap.answer } }
        return when (grade) {
            Grade.CORRECT -> send(number, Step.CHOOSE, right, memory, millis)
            Grade.WRONG -> send(number, Step.CHOOSE, wrong, memory, millis)
            Grade.CORRECT_WITH_HINT ->
                send(number, Step.WRITE, listOf("goed"), memory, 0).send(number, Step.HINT, right, memory, millis)
        }
    }

    private fun answered(
        size: Int,
        vararg grades: Grade,
    ): PracticeTest = grades.foldIndexed(test(size)) { index, test, grade -> test.respond(index + 1, grade) }

    private fun memory(
        level: Int,
        mastered: Boolean = false,
    ) = MemoryState.NEW.copy(level = ReviewLevel(level), mastered = mastered)

    private fun assertNoResult(test: PracticeTest) {
        assertThatThrownBy { test.result() }.isInstanceOfSatisfying(FunctionalException::class.java) {
            assertThat(it.code).isEqualTo(ErrorCode.PRACTICE_RESULT_NOT_FOUND.code)
        }
    }

    @Test
    fun givenACompletedReview_whenResult_thenItAddsUpTheAnswersInOrder() {
        val test = test(2).respond(1, Grade.CORRECT, millis = 11_000).respond(2, Grade.WRONG, millis = 4_000)

        val result = test.result()

        assertThat(result.status).isEqualTo(PracticeTestStatus.COMPLETED)
        assertThat(result.finishedAt).isEqualTo(NOW)
        assertThat(listOf(result.questions, result.answered, result.correct, result.correctWithHint, result.wrong))
            .containsExactly(2, 2, 1, 0, 1)
        assertThat(result.elapsed).isEqualTo(Duration.ofMillis(15_000))
        assertThat(result.answers.map { it.questionId }).containsExactlyElementsOf(test.questions.map { it.id })
    }

    @ParameterizedTest
    @CsvSource("15,2,3,85", "5,0,2,71", "4,0,0,100", "3,1,0,100", "0,0,2,0")
    fun givenAnswers_whenResult_thenTheScoreCountsTheHintAsRight(
        correct: Int,
        withHint: Int,
        wrong: Int,
        score: Int,
    ) {
        val grades =
            List(correct) { Grade.CORRECT } + List(withHint) { Grade.CORRECT_WITH_HINT } + List(wrong) { Grade.WRONG }
        val writable = withHint > 0
        val start = test(grades.size, if (writable) GapMode.WRITE else GapMode.CHOICE)
        val test =
            grades.foldIndexed(start) { index, test, grade ->
                if (writable) test.write(index + 1, grade) else test.respond(index + 1, grade)
            }

        val result = test.result()

        assertThat(result.scorePercentage).isEqualTo(score)
        assertThat(result.correctWithHint).isEqualTo(withHint)
        assertThat(result.perfect).isEqualTo(withHint == 0 && wrong == 0)
    }

    private fun PracticeTest.write(
        number: Int,
        grade: Grade,
    ): PracticeTest =
        when (grade) {
            Grade.CORRECT -> send(number, Step.WRITE, listOf("went"))
            Grade.CORRECT_WITH_HINT -> respond(number, grade)
            Grade.WRONG -> send(number, Step.WRITE, listOf("goed")).send(number, Step.SOLUTION, emptyList())
        }

    @Test
    fun givenAnAbandonedReviewWithEverythingRight_whenResult_thenItIsNotPerfect() {
        val result = answered(3, Grade.CORRECT, Grade.CORRECT).abandon(NOW).result()

        assertThat(result.status).isEqualTo(PracticeTestStatus.ABANDONED)
        assertThat(result.scorePercentage).isEqualTo(100)
        assertThat(result.perfect).isFalse()
        assertThat(result.questions).isEqualTo(3)
        assertThat(result.answered).isEqualTo(2)
    }

    @Test
    fun givenSkippedAndHalfAnsweredQuestions_whenResult_thenTheyAreLeftOut() {
        val other = entry()
        val test =
            test(3, GapMode.WRITE) { if (it == 1) other else gap }
                .send(1, Step.WRITE, listOf("went"))
                .skip(checkNotNull(other.id), NOW)
                .send(3, Step.WRITE, listOf("goed"))
                .abandon(NOW)

        val result = test.result()

        assertThat(result.questions).isEqualTo(2)
        assertThat(result.answers.map { it.questionId }).containsExactly(test.questions.first().id)
    }

    @Test
    fun givenNoAnswersOrAnOpenReview_whenResult_thenThereIsNone() {
        assertNoResult(test(2).abandon(NOW))
        assertNoResult(answered(2, Grade.CORRECT))
    }

    @Test
    fun givenAChooseQuestion_whenTheOriginalIsChosen_thenTheResponseIsThatSentence() {
        val result =
            test(1) { choice }.send(1, Step.CHOOSE, listOf("I am agree with you.")).result()

        val answer = result.answers.single()
        assertThat(answer.response).containsExactly("I am agree with you.")
        assertThat(answer.sentence).isEqualTo("I agree with you.")
        assertThat(answer.entryId).isEqualTo(choice.id)
        assertThat(answer.entryType).isEqualTo(choice.type)
    }

    @Test
    fun givenAGapAnsweredWrong_whenResult_thenItBringsTheChosenOptionAndWhatChanged() {
        val answer =
            test(1)
                .respond(1, Grade.WRONG)
                .result()
                .answers
                .single()

        assertThat(answer.grade).isEqualTo(Grade.WRONG)
        assertThat(answer.response).hasSize(1).doesNotContain("went")
        assertThat(answer.changes).containsExactly(TextRange(12, 16))
    }

    @Test
    fun givenAFailedHint_whenResult_thenTheResponseIsWhatWasPickedWithIt() {
        val start = test(1, GapMode.WRITE).send(1, Step.WRITE, listOf("goed"))
        val exercise = start.questions.single().exercise as Exercise.FillGap
        val picked = exercise.gaps.map { gap -> gap.options.first { it != gap.answer } }

        val answer =
            start
                .send(1, Step.HINT, picked)
                .result()
                .answers
                .single()

        assertThat(answer.response).isEqualTo(picked)
    }

    @Test
    fun givenTheSolutionWasAskedFor_whenResult_thenWhatWasWrittenIsKept() {
        val test =
            test(2, GapMode.WRITE) { if (it == 0) gap else twoGaps }
                .send(1, Step.WRITE, listOf("goed"))
                .send(1, Step.SOLUTION, emptyList())
                .send(2, Step.WRITE, listOf("have been", "from"))
                .send(2, Step.SOLUTION, emptyList())

        assertThat(test.questions.map { it.writtenAttempt })
            .containsExactly(listOf("goed"), listOf("have been", "from"))
        assertThat(test.result().answers.map { it.grade to it.response })
            .containsExactly(Grade.WRONG to listOf("goed"), Grade.WRONG to listOf("have been", "from"))
    }

    @ParameterizedTest
    @CsvSource(
        "5,false,CORRECT,true,false",
        "5,true,CORRECT,false,false",
        "4,false,CORRECT,false,false",
        "2,false,WRONG,false,true",
        "5,true,WRONG,false,true",
        "1,false,WRONG,false,false",
        "3,false,CORRECT,false,false",
    )
    fun givenALevel_whenAnswered_thenItSaysIfItWasMasteredOrStartsAgain(
        level: Int,
        mastered: Boolean,
        grade: Grade,
        becameMastered: Boolean,
        restarted: Boolean,
    ) {
        val answer =
            test(1)
                .respond(1, grade, memory(level, mastered))
                .result()
                .answers
                .single()

        assertThat(answer.mastered).isEqualTo(becameMastered)
        assertThat(answer.restarted).isEqualTo(restarted)
    }

    @Test
    fun givenANewEntry_whenFailed_thenItDoesNotStartAgain() {
        assertThat(
            test(1)
                .respond(1, Grade.WRONG)
                .result()
                .answers
                .single()
                .restarted,
        ).isFalse()
    }
}
