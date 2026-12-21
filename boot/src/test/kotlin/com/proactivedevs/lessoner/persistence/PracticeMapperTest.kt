package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.QuestionDraft
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.practice.Step
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ReviewItemDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.PracticeMapperImpl
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.ValueObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.random.Random

class PracticeMapperTest {
    private val mapper =
        PracticeMapperImpl().also {
            ReflectionTestUtils.setField(it, "valueObjectMapper", ValueObjectMapper())
        }

    @Test
    fun givenAReviewItemRow_whenMapped_thenKeepsEveryField() {
        // Given
        val entryId = UUID.randomUUID()
        val ownerId = UUID.randomUUID()
        val reviewedAt = Instant.parse("2026-12-01T10:15:30Z")
        val dueAt = Instant.parse("2027-01-30T10:15:30Z")
        val db = ReviewItemDb(entryId, ownerId, 4, true, reviewedAt, dueAt)

        // When
        val item = this.mapper.toReviewItem(db)

        // Then
        assertThat(item).isEqualTo(
            ReviewItem(EntryId(entryId), OwnerId(ownerId), MemoryState(ReviewLevel(4), true, reviewedAt, dueAt)),
        )
    }

    @Test
    fun givenAReviewItemWithItsCounters_whenMappedToTheRowAndBack_thenKeepsEveryField() {
        val memory =
            MemoryState(
                level = ReviewLevel(3),
                mastered = false,
                reviewedAt = Instant.parse("2026-12-01T10:00:00Z"),
                dueAt = Instant.parse("2026-12-08T10:00:00Z"),
                lapses = 4,
                writingFailureStreak = 2,
                recoveryHits = 1,
            )
        val item = ReviewItem(EntryId(UUID.randomUUID()), OwnerId(UUID.randomUUID()), memory)

        assertThat(this.mapper.toReviewItem(this.mapper.toDb(item))).isEqualTo(item)
    }

    @Test
    fun givenATestWithEveryKindOfQuestion_whenMappedToTheRowsAndBack_thenIsTheSame() {
        // Given
        val owner = OwnerId(UUID.randomUUID())
        val now = Instant.parse("2026-12-10T17:00:00Z")

        fun draft(
            original: String,
            corrected: String,
            mode: GapMode,
        ): QuestionDraft {
            val entry =
                Entry.register(owner, EntryText.of(original), EntryText.of(corrected), null, emptySet(), null, now)
            return QuestionDraft(entry, ExerciseFactory.create(entry, emptyList(), mode, Random(1)))
        }
        val prepared =
            PracticeTest.prepare(
                owner,
                listOf(
                    draft("I am agree.", "I agree.", GapMode.CHOICE),
                    draft("I have gone home yesterday", "I went home yesterday", GapMode.WRITE),
                    draft("I listen music.", "I listen to music.", GapMode.CHOICE),
                    draft("I am agree too.", "I agree too.", GapMode.CHOICE),
                ),
                now,
            )
        val (first, second, third, fourth) = prepared.questions
        val answered =
            prepared
                .answer(first.id, Step.CHOOSE, listOf("I agree."), Duration.ofMillis(10), null, now)
                .test
                .answer(second.id, Step.WRITE, listOf("goed"), Duration.ofMillis(20), null, now)
                .test
        val closed =
            answered
                .answer(
                    second.id,
                    Step.HINT,
                    listOf("went"),
                    Duration.ofMillis(30),
                    MemoryState.NEW.copy(level = ReviewLevel(3)),
                    now,
                ).test
        val test = closed.skip(fourth.entryId!!, now).abandon(now)

        listOf(prepared, answered, closed, test).forEach {
            // When
            val db = this.mapper.toDb(it)

            // Then
            assertThat(this.mapper.toPracticeTest(db)).isEqualTo(it)
            assertThat(db.questions.toInt()).isEqualTo(it.totalQuestions)
            assertThat(db.answered.toInt()).isEqualTo(it.answeredQuestions)
            assertThat(db.lastAnsweredAt).isEqualTo(it.lastAnsweredAt)
        }
        assertThat(third.id).isEqualTo(test.questions[2].id)
    }
}
