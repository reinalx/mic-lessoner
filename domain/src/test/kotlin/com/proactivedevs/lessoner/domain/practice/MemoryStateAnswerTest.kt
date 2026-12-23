package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.NOW
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration

class MemoryStateAnswerTest {
    private fun level(
        value: Int,
        mastered: Boolean = false,
    ) = MemoryState.NEW.copy(level = ReviewLevel(value), mastered = mastered)

    private fun MemoryState.days() = Duration.between(this.reviewedAt, this.dueAt).toDays()

    private fun MemoryState.after(vararg answers: Pair<Grade, GapMode>) =
        answers.fold(this) { state, (grade, mode) -> state.answered(grade, mode, NOW) }

    @Test
    fun givenANewEntry_whenRight_thenItGoesUpToTwoAndComesBackInThreeDays() {
        val state = MemoryState.NEW.answered(Grade.CORRECT, GapMode.CHOICE, NOW)

        assertThat(state.level).isEqualTo(ReviewLevel(2))
        assertThat(state.reviewedAt).isEqualTo(NOW)
        assertThat(state.days()).isEqualTo(3)
    }

    @Test
    fun givenLevelFour_whenRight_thenItReachesFiveWithoutBeingMastered() {
        val state = level(4).answered(Grade.CORRECT, GapMode.WRITE, NOW)

        assertThat(state.level).isEqualTo(ReviewLevel.LAST)
        assertThat(state.mastered).isFalse()
    }

    @Test
    fun givenLevelFive_whenRight_thenItIsMasteredAndComesBackInSixtyDays() {
        val state = level(5).answered(Grade.CORRECT, GapMode.WRITE, NOW)

        assertThat(state.mastered).isTrue()
        assertThat(state.days()).isEqualTo(60)
        assertThat(state.answered(Grade.CORRECT, GapMode.WRITE, NOW).mastered).isTrue()
    }

    @Test
    fun givenLevelThree_whenRightWithTheHint_thenItStays() {
        val state = level(3).answered(Grade.CORRECT_WITH_HINT, GapMode.WRITE, NOW)

        assertThat(state.level).isEqualTo(ReviewLevel(3))
        assertThat(state.days()).isEqualTo(7)
        assertThat(state.lapses).isZero()
    }

    @Test
    fun givenAMasteredEntry_whenWrong_thenItGoesBackToOne() {
        val state = level(5, mastered = true).answered(Grade.WRONG, GapMode.WRITE, NOW)

        assertThat(state.level).isEqualTo(ReviewLevel.FIRST)
        assertThat(state.mastered).isFalse()
        assertThat(state.days()).isEqualTo(1)
        assertThat(state.lapses).isEqualTo(1)
    }

    @Test
    fun givenTwoWrittenFailuresInARow_whenTwoRightChoices_thenItWritesAgain() {
        val hint = Grade.CORRECT_WITH_HINT to GapMode.WRITE
        val recovering = level(3).after(hint, hint)
        assertThat(recovering.isRecovering).isTrue()

        val once = recovering.after(Grade.CORRECT to GapMode.CHOICE, Grade.WRONG to GapMode.CHOICE)
        assertThat(once.isRecovering).isTrue()
        assertThat(once.recoveryHits).isEqualTo(1)

        val twice = once.after(Grade.CORRECT to GapMode.CHOICE)
        assertThat(twice.isRecovering).isFalse()
        assertThat(twice.writingFailureStreak).isZero()
        assertThat(twice.recoveryHits).isZero()
    }

    @Test
    fun givenAWrittenFailure_whenWrittenRight_thenTheStreakStartsOver() {
        val state =
            level(3).after(Grade.WRONG to GapMode.WRITE, Grade.CORRECT to GapMode.WRITE, Grade.WRONG to GapMode.WRITE)

        assertThat(state.writingFailureStreak).isEqualTo(1)
        assertThat(state.isRecovering).isFalse()
    }

    @Test
    fun givenRightAndWrongAnswers_thenOnlyTheRightOnesAreHits() {
        val state =
            level(2).after(
                Grade.CORRECT to GapMode.CHOICE,
                Grade.CORRECT_WITH_HINT to GapMode.WRITE,
                Grade.WRONG to GapMode.WRITE,
            )

        assertThat(state.hits).isEqualTo(2)
        assertThat(state.lapses).isEqualTo(1)
    }

    @Test
    fun givenAMasteredEntry_whenRightAgain_thenItKeepsWhenItWasMastered() {
        val later = NOW.plus(Duration.ofDays(60))
        val mastered = level(5).answered(Grade.CORRECT, GapMode.WRITE, NOW)

        assertThat(mastered.masteredAt).isEqualTo(NOW)
        assertThat(mastered.answered(Grade.CORRECT, GapMode.WRITE, later).masteredAt).isEqualTo(NOW)
        assertThat(mastered.answered(Grade.CORRECT_WITH_HINT, GapMode.WRITE, later).masteredAt).isEqualTo(NOW)
    }

    @Test
    fun givenAMasteredEntry_whenFailedAndMasteredAgain_thenTheDateIsTheNewOne() {
        val later = NOW.plus(Duration.ofDays(90))
        val failed = level(5).answered(Grade.CORRECT, GapMode.WRITE, NOW).answered(Grade.WRONG, GapMode.WRITE, NOW)

        assertThat(failed.masteredAt).isNull()
        val again =
            (1..5).fold(failed) { state, _ -> state.answered(Grade.CORRECT, GapMode.WRITE, later) }
        assertThat(again.masteredAt).isEqualTo(later)
    }

    @Test
    fun givenAWrittenFailure_whenAChoiceIsRight_thenTheStreakIsKept() {
        val state = level(3).after(Grade.WRONG to GapMode.WRITE, Grade.CORRECT to GapMode.CHOICE)

        assertThat(state.writingFailureStreak).isEqualTo(1)
        assertThat(state.recoveryHits).isZero()
    }
}
