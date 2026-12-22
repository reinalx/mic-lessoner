package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

data class AnsweredQuestion(
    val questionId: PracticeQuestionId,
    val entryId: EntryId?,
    val entryType: EntryType,
    val grade: Grade,
    val response: List<String>,
    val sentence: String,
    val changes: List<TextRange>,
    val mastered: Boolean,
    val restarted: Boolean,
)

data class PracticeTestResult(
    val id: PracticeTestId,
    val status: PracticeTestStatus,
    val finishedAt: Instant,
    val questions: Int,
    val elapsed: Duration,
    val answers: List<AnsweredQuestion>,
) {
    val answered: Int get() = this.answers.size

    val correct: Int get() = count(Grade.CORRECT)

    val correctWithHint: Int get() = count(Grade.CORRECT_WITH_HINT)

    val wrong: Int get() = count(Grade.WRONG)

    val scorePercentage: Int get() = (100.0 * (this.answered - this.wrong) / this.answered).roundToInt()

    val perfect: Boolean get() = this.status == PracticeTestStatus.COMPLETED && this.correct == this.answered

    private fun count(grade: Grade): Int = this.answers.count { it.grade == grade }

    companion object {
        fun of(test: PracticeTest): PracticeTestResult {
            val endedAt = test.endedAt
            val answered = test.questions.filter { it.state == QuestionState.ANSWERED }.sortedBy { it.position }
            if (endedAt == null || answered.isEmpty()) {
                throw FunctionalException(ErrorCode.PRACTICE_RESULT_NOT_FOUND)
            }
            return PracticeTestResult(
                id = test.id,
                status = test.status,
                finishedAt = endedAt,
                questions = test.totalQuestions,
                elapsed = answered.fold(Duration.ZERO) { total, question -> total + question.elapsed },
                answers = answered.map { answeredQuestion(it, checkNotNull(it.answer)) },
            )
        }

        private fun answeredQuestion(
            question: Question,
            answer: Answer,
        ): AnsweredQuestion {
            val before = answer.levelBefore
            return AnsweredQuestion(
                questionId = question.id,
                entryId = question.entryId,
                entryType = question.snapshot.type,
                grade = answer.grade,
                // Asking for the solution is answered with nothing, so what was written is what the student said
                response = answer.response.ifEmpty { question.writtenAttempt.orEmpty() },
                sentence = question.snapshot.correctedText,
                changes = question.correction().changes,
                mastered = answer.levelAfter.mastered && before?.mastered != true,
                restarted =
                    answer.grade == Grade.WRONG &&
                        before != null &&
                        (before.mastered || before.level.value > ReviewLevel.FIRST.value),
            )
        }
    }
}
