package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import com.proactivedevs.lessoner.domain.practice.exercise.SentenceDiff
import java.time.Duration
import java.time.Instant

enum class QuestionState { PENDING, WRITE_FAILED, ANSWERED, SKIPPED }

data class EntrySnapshot(
    val type: EntryType,
    val originalText: String,
    val correctedText: String,
    val explanation: String?,
)

data class LevelSnapshot(
    val level: ReviewLevel,
    val mastered: Boolean,
)

data class Answer(
    val response: List<String>,
    val grade: Grade,
    val hintUsed: Boolean,
    val answeredAt: Instant,
    val levelBefore: LevelSnapshot?,
    val levelAfter: LevelSnapshot,
)

data class Correction(
    val sentence: String,
    val changes: List<TextRange>,
    val answer: List<String>,
    val explanation: String?,
)

data class Question(
    val id: PracticeQuestionId,
    val position: Int,
    val entryId: EntryId?,
    val snapshot: EntrySnapshot,
    val exercise: Exercise,
    val state: QuestionState = QuestionState.PENDING,
    val elapsed: Duration = Duration.ZERO,
    val writtenAttempt: List<String>? = null,
    val answer: Answer? = null,
) {
    val isOpen: Boolean get() = this.state == QuestionState.PENDING || this.state == QuestionState.WRITE_FAILED

    val gapMode: GapMode get() = (this.exercise as? Exercise.FillGap)?.mode ?: GapMode.CHOICE

    fun correction(): Correction =
        Correction(
            sentence = this.snapshot.correctedText,
            changes =
                SentenceDiff
                    .of(this.snapshot.originalText, this.snapshot.correctedText)
                    .parts
                    .mapNotNull { it.addedRange },
            answer =
                when (val exercise = this.exercise) {
                    is Exercise.ChooseCorrect -> listOf(exercise.sentences[exercise.correctIndex])
                    is Exercise.FillGap -> exercise.gaps.map { it.answer }
                },
            explanation = this.snapshot.explanation,
        )
}
