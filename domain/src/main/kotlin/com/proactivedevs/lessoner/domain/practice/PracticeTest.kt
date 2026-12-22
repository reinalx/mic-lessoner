package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.exercise.AnswerMatcher
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

enum class PracticeTestStatus { IN_PROGRESS, COMPLETED, ABANDONED }

data class QuestionDraft(
    val entry: Entry,
    val exercise: Exercise,
)

data class PracticeTest(
    val id: PracticeTestId,
    val ownerId: OwnerId,
    val startedAt: Instant,
    val questions: List<Question>,
    val status: PracticeTestStatus = PracticeTestStatus.IN_PROGRESS,
    val endedAt: Instant? = null,
) {
    val totalQuestions: Int get() = this.questions.count { it.state != QuestionState.SKIPPED }

    val answeredQuestions: Int get() = this.questions.count { it.state == QuestionState.ANSWERED }

    val lastAnsweredAt: Instant? get() = this.questions.mapNotNull { it.answer?.answeredAt }.maxOrNull()

    val currentQuestion: Question?
        get() =
            this.questions
                .takeIf { this.status == PracticeTestStatus.IN_PROGRESS }
                ?.filter { it.isOpen }
                ?.minByOrNull { it.position }

    /** Every question was skipped before any answer, so there is no review left to keep. */
    val isEmpty: Boolean get() = this.totalQuestions == 0

    fun result(): PracticeTestResult = PracticeTestResult.of(this)

    fun numberOf(question: Question): Int =
        this.questions.count { it.state != QuestionState.SKIPPED && it.position <= question.position }

    fun answer(
        questionId: PracticeQuestionId,
        step: Step,
        response: List<String>,
        elapsed: Duration,
        memory: MemoryState?,
        now: Instant,
    ): AnswerOutcome {
        val question =
            this.questions.find { it.id == questionId }
                ?: throw FunctionalException(ErrorCode.PRACTICE_QUESTION_NOT_FOUND)
        return savedOutcome(question, step) ?: corrected(open(question), step, response, elapsed, memory, now)
    }

    fun abandon(now: Instant): PracticeTest =
        when (this.status) {
            PracticeTestStatus.ABANDONED -> this
            PracticeTestStatus.COMPLETED -> throw FunctionalException(ErrorCode.PRACTICE_TEST_FINISHED)
            PracticeTestStatus.IN_PROGRESS -> end(PracticeTestStatus.ABANDONED, now)
        }

    fun skip(
        entryId: EntryId,
        now: Instant,
    ): PracticeTest {
        if (this.status != PracticeTestStatus.IN_PROGRESS) return this
        val skipped =
            copy(
                questions =
                    this.questions.map {
                        if (it.entryId == entryId && it.isOpen) it.copy(state = QuestionState.SKIPPED) else it
                    },
            )
        return skipped.completeIfDone(now)
    }

    /** A step that was already saved answers again with what was saved, so retrying changes nothing. */
    private fun savedOutcome(
        question: Question,
        step: Step,
    ): AnswerOutcome? {
        val answer = question.answer
        return when {
            answer != null && step in stepsOf(question.exercise) ->
                AnswerOutcome(this, question.id, answer.grade.outcome(), answer.response, question.correction())
            question.state == QuestionState.WRITE_FAILED && step == Step.WRITE && this.currentQuestion != null ->
                retry(this, question)
            else -> null
        }
    }

    private fun open(question: Question): Question {
        if (question.state == QuestionState.ANSWERED) throw invalidAnswer()
        if (this.status != PracticeTestStatus.IN_PROGRESS) {
            throw FunctionalException(ErrorCode.PRACTICE_TEST_FINISHED)
        }
        if (question.id != this.currentQuestion?.id) {
            throw FunctionalException(ErrorCode.PRACTICE_QUESTION_UNAVAILABLE)
        }
        return question
    }

    private fun corrected(
        question: Question,
        step: Step,
        response: List<String>,
        elapsed: Duration,
        memory: MemoryState?,
        now: Instant,
    ): AnswerOutcome {
        val grade = gradeOf(question, step, response)
        val timed = question.copy(elapsed = question.elapsed + elapsed)
        if (grade == null) {
            val failed = timed.copy(state = QuestionState.WRITE_FAILED, writtenAttempt = response)
            return retry(replace(failed), failed)
        }
        val answeredAt = now.truncatedTo(ChronoUnit.MICROS)
        val after = (memory ?: MemoryState.NEW).answered(grade, question.gapMode, answeredAt)
        val answered =
            timed.copy(
                state = QuestionState.ANSWERED,
                answer =
                    Answer(
                        response = response,
                        grade = grade,
                        hintUsed = step == Step.HINT,
                        answeredAt = answeredAt,
                        levelBefore = memory?.let { LevelSnapshot(it.level, it.mastered) },
                        levelAfter = LevelSnapshot(after.level, after.mastered),
                    ),
            )
        val test = replace(answered).completeIfDone(answeredAt)
        return AnswerOutcome(test, question.id, grade.outcome(), response, answered.correction(), after)
    }

    /** Null when the written answer is wrong and can still be retried with the hint. */
    private fun gradeOf(
        question: Question,
        step: Step,
        response: List<String>,
    ): Grade? {
        if (step !in stepsOf(question.exercise)) throw invalidAnswer()
        val failedWriting = question.state == QuestionState.WRITE_FAILED
        if ((step == Step.HINT || step == Step.SOLUTION) != failedWriting) throw invalidAnswer()
        return when (val exercise = question.exercise) {
            is Exercise.ChooseCorrect -> {
                val chosen = response.singleOrNull()?.takeIf { it in exercise.sentences } ?: throw invalidAnswer()
                gradeIf(chosen == exercise.sentences[exercise.correctIndex], Grade.CORRECT)
            }
            is Exercise.FillGap -> gradeGaps(exercise, step, response)
        }
    }

    private fun gradeGaps(
        exercise: Exercise.FillGap,
        step: Step,
        response: List<String>,
    ): Grade? {
        if (step == Step.SOLUTION) {
            if (response.isNotEmpty()) throw invalidAnswer()
            return Grade.WRONG
        }
        if (response.size != exercise.gaps.size) throw invalidAnswer()
        val filled = response.zip(exercise.gaps)
        if (step == Step.WRITE) {
            val written = filled.all { (text, gap) -> AnswerMatcher.matches(text, gap.answer) }
            return Grade.CORRECT.takeIf { written }
        }
        if (filled.any { (option, gap) -> option !in gap.options }) throw invalidAnswer()
        val picked = filled.all { (option, gap) -> option == gap.answer }
        return gradeIf(picked, if (step == Step.HINT) Grade.CORRECT_WITH_HINT else Grade.CORRECT)
    }

    private fun gradeIf(
        correct: Boolean,
        grade: Grade,
    ): Grade = if (correct) grade else Grade.WRONG

    private fun stepsOf(exercise: Exercise): Set<Step> =
        if (exercise is Exercise.FillGap && exercise.mode == GapMode.WRITE) {
            setOf(Step.WRITE, Step.HINT, Step.SOLUTION)
        } else {
            setOf(Step.CHOOSE)
        }

    private fun retry(
        test: PracticeTest,
        question: Question,
    ): AnswerOutcome =
        AnswerOutcome(test, question.id, Outcome.RETRY, question.writtenAttempt.orEmpty(), correction = null)

    private fun Grade.outcome(): Outcome = Outcome.valueOf(this.name)

    private fun replace(question: Question): PracticeTest =
        copy(questions = this.questions.map { if (it.id == question.id) question else it })

    private fun completeIfDone(now: Instant): PracticeTest =
        if (this.questions.none { it.isOpen } && !this.isEmpty) end(PracticeTestStatus.COMPLETED, now) else this

    private fun end(
        status: PracticeTestStatus,
        now: Instant,
    ): PracticeTest = copy(status = status, endedAt = now.truncatedTo(ChronoUnit.MICROS))

    private fun invalidAnswer(): FunctionalException = FunctionalException(ErrorCode.INVALID_PRACTICE_ANSWER)

    companion object {
        fun prepare(
            ownerId: OwnerId,
            drafts: List<QuestionDraft>,
            now: Instant,
        ): PracticeTest {
            require(drafts.size in 1..PracticeSelection.MAX_QUESTIONS) { "A review needs between 1 and 20 questions" }
            require(drafts.all { it.entry.ownerId == ownerId }) { "The entries must belong to the owner" }
            return PracticeTest(
                id = PracticeTestId.new(),
                ownerId = ownerId,
                startedAt = now.truncatedTo(ChronoUnit.MICROS),
                questions =
                    drafts.mapIndexed { index, (entry, exercise) ->
                        Question(
                            id = PracticeQuestionId.new(),
                            position = index + 1,
                            entryId = entry.id,
                            snapshot =
                                EntrySnapshot(
                                    type = entry.type,
                                    originalText = entry.originalText.value,
                                    correctedText = entry.correctedText.value,
                                    explanation = entry.explanation?.value,
                                ),
                            exercise = exercise,
                        )
                    },
            )
        }
    }
}
