package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import java.time.Duration
import java.time.Instant

data class MemoryState(
    val level: ReviewLevel,
    val mastered: Boolean,
    val reviewedAt: Instant,
    val dueAt: Instant,
    val lapses: Int = 0,
    val writingFailureStreak: Int = 0,
    val recoveryHits: Int = 0,
) {
    val isRecovering: Boolean get() = this.writingFailureStreak >= FAILURES_TO_RECOVER

    fun isDue(endOfToday: Instant): Boolean = this.dueAt < endOfToday

    fun answered(
        grade: Grade,
        mode: GapMode,
        at: Instant,
    ): MemoryState {
        val scheduled =
            when (grade) {
                Grade.CORRECT ->
                    reviewed(this.level.next(), this.mastered || this.level == ReviewLevel.LAST, at)
                Grade.CORRECT_WITH_HINT -> reviewed(this.level, this.mastered, at)
                Grade.WRONG -> reviewed(ReviewLevel.FIRST, mastered = false, at = at)
            }
        val lapses = this.lapses + if (grade == Grade.WRONG) 1 else 0
        return when {
            mode == GapMode.WRITE ->
                scheduled.copy(
                    lapses = lapses,
                    writingFailureStreak = if (grade == Grade.CORRECT) 0 else this.writingFailureStreak + 1,
                    recoveryHits = 0,
                )
            this.isRecovering && grade == Grade.CORRECT && this.recoveryHits + 1 >= HITS_TO_WRITE_AGAIN ->
                scheduled.copy(lapses = lapses)
            else ->
                scheduled.copy(
                    lapses = lapses,
                    writingFailureStreak = this.writingFailureStreak,
                    recoveryHits = this.recoveryHits + if (this.isRecovering && grade == Grade.CORRECT) 1 else 0,
                )
        }
    }

    companion object {
        private const val FAILURES_TO_RECOVER = 2
        private const val HITS_TO_WRITE_AGAIN = 2

        val MASTERED_INTERVAL: Duration = Duration.ofDays(60)

        /** The state of an entry never practiced, before its first answer. */
        val NEW = MemoryState(ReviewLevel.FIRST, false, Instant.EPOCH, Instant.EPOCH)

        fun reviewed(
            level: ReviewLevel,
            mastered: Boolean,
            at: Instant,
        ): MemoryState = MemoryState(level, mastered, at, at + if (mastered) MASTERED_INTERVAL else level.interval)
    }
}
