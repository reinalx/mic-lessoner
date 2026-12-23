package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.Answer
import com.proactivedevs.lessoner.domain.practice.EntrySnapshot
import com.proactivedevs.lessoner.domain.practice.LevelSnapshot
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.PracticeQuestionId
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.PracticeTestStatus
import com.proactivedevs.lessoner.domain.practice.Question
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.Gap
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ExerciseJson
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.GapJson
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PracticeQuestionDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PracticeTestDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ReviewItemDb
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.time.Duration
import java.util.UUID

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
abstract class PracticeMapper {
    @Mapping(source = "id", target = "id")
    abstract fun toProgress(db: PracticeTestDb): PracticeTestProgress

    @Mapping(source = "entryId", target = "entryId")
    @Mapping(source = "ownerId", target = "ownerId")
    @Mapping(source = "db", target = "memory")
    abstract fun toReviewItem(db: ReviewItemDb): ReviewItem

    fun toMemoryState(db: ReviewItemDb): MemoryState =
        MemoryState(
            level = ReviewLevel(db.level.toInt()),
            mastered = db.mastered,
            reviewedAt = db.reviewedAt,
            dueAt = db.dueAt,
            lapses = db.lapses,
            writingFailureStreak = db.writingFailureStreak.toInt(),
            recoveryHits = db.recoveryHits.toInt(),
            hits = db.hits,
            masteredAt = db.masteredAt,
        )

    fun toDb(item: ReviewItem): ReviewItemDb =
        ReviewItemDb(
            entryId = item.entryId.value,
            ownerId = item.ownerId.value,
            level =
                item.memory.level.value
                    .toShort(),
            mastered = item.memory.mastered,
            reviewedAt = item.memory.reviewedAt,
            dueAt = item.memory.dueAt,
            lapses = item.memory.lapses,
            writingFailureStreak = item.memory.writingFailureStreak.toShort(),
            recoveryHits = item.memory.recoveryHits.toShort(),
            hits = item.memory.hits,
            masteredAt = item.memory.masteredAt,
        )

    fun toPracticeTest(db: PracticeTestDb): PracticeTest =
        PracticeTest(
            id = PracticeTestId(db.id),
            ownerId = OwnerId(db.ownerId),
            startedAt = db.startedAt,
            questions = db.items.map(::toQuestion),
            status = db.outcome ?: PracticeTestStatus.IN_PROGRESS,
            endedAt = db.endedAt,
        )

    fun toDb(test: PracticeTest): PracticeTestDb =
        PracticeTestDb(
            id = test.id.value,
            ownerId = test.ownerId.value,
            startedAt = test.startedAt,
            questions = test.totalQuestions.toShort(),
            answered = test.answeredQuestions.toShort(),
            lastAnsweredAt = test.lastAnsweredAt,
            endedAt = test.endedAt,
            outcome = test.status.takeIf { it != PracticeTestStatus.IN_PROGRESS },
            items = test.questions.mapTo(mutableListOf(), ::toDb),
        )

    private fun toQuestion(db: PracticeQuestionDb): Question =
        Question(
            id = PracticeQuestionId(db.id),
            position = db.position.toInt(),
            entryId = db.entryId?.let(::EntryId),
            snapshot = EntrySnapshot(db.entryType, db.originalText, db.correctedText, db.explanation),
            exercise = toExercise(db.exercise),
            state = db.state,
            elapsed = Duration.ofMillis(db.elapsedMs.toLong()),
            writtenAttempt = db.writtenAttempt?.toList(),
            answer = toAnswer(db),
        )

    private fun toAnswer(db: PracticeQuestionDb): Answer? {
        val answeredAt = db.answeredAt ?: return null
        return Answer(
            response = db.response?.toList().orEmpty(),
            grade = requireNotNull(db.grade),
            hintUsed = db.hintUsed == true,
            answeredAt = answeredAt,
            levelBefore = toLevel(db.levelBefore, db.masteredBefore),
            levelAfter = requireNotNull(toLevel(db.levelAfter, db.masteredAfter)),
        )
    }

    private fun toLevel(
        level: Short?,
        mastered: Boolean?,
    ): LevelSnapshot? = level?.let { LevelSnapshot(ReviewLevel(it.toInt()), mastered == true) }

    private fun toDb(question: Question): PracticeQuestionDb =
        PracticeQuestionDb(
            id = question.id.value,
            position = question.position.toShort(),
            entryId = question.entryId?.value,
            entryType = question.snapshot.type,
            originalText = question.snapshot.originalText,
            correctedText = question.snapshot.correctedText,
            explanation = question.snapshot.explanation,
            exercise = toJson(question.exercise),
            state = question.state,
            writtenAttempt = question.writtenAttempt?.toTypedArray(),
            response = question.answer?.response?.toTypedArray(),
            grade = question.answer?.grade,
            hintUsed = question.answer?.hintUsed,
            elapsedMs = question.elapsed.toMillis().toInt(),
            answeredAt = question.answer?.answeredAt,
            levelBefore =
                question.answer
                    ?.levelBefore
                    ?.level
                    ?.value
                    ?.toShort(),
            masteredBefore = question.answer?.levelBefore?.mastered,
            levelAfter =
                question.answer
                    ?.levelAfter
                    ?.level
                    ?.value
                    ?.toShort(),
            masteredAfter = question.answer?.levelAfter?.mastered,
        )

    private fun toExercise(json: ExerciseJson): Exercise =
        when (json.kind) {
            CHOOSE_CORRECT -> Exercise.ChooseCorrect(json.sentences, json.correctIndex)
            FILL_GAP ->
                Exercise.FillGap(
                    parts = json.parts,
                    gaps = json.gaps.map { Gap(it.answer, it.said, it.options) },
                    mode = GapMode.valueOf(requireNotNull(json.mode)),
                )
            else -> error("Unknown exercise kind ${json.kind}")
        }

    private fun toJson(exercise: Exercise): ExerciseJson =
        when (exercise) {
            is Exercise.ChooseCorrect ->
                ExerciseJson(CHOOSE_CORRECT, sentences = exercise.sentences, correctIndex = exercise.correctIndex)
            is Exercise.FillGap ->
                ExerciseJson(
                    kind = FILL_GAP,
                    parts = exercise.parts,
                    gaps = exercise.gaps.map { GapJson(it.answer, it.said, it.options) },
                    mode = exercise.mode.name,
                )
        }

    fun toPracticeTestId(value: UUID): PracticeTestId = PracticeTestId(value)

    fun toInt(value: Short): Int = value.toInt()

    private companion object {
        const val CHOOSE_CORRECT = "CHOOSE_CORRECT"
        const val FILL_GAP = "FILL_GAP"
    }
}
