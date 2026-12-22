package com.proactivedevs.lessoner.domain.practice

import java.time.Duration
import java.time.Instant

data class MemoryState(
    val level: ReviewLevel,
    val mastered: Boolean,
    val reviewedAt: Instant,
    val dueAt: Instant,
) {
    fun isDue(endOfToday: Instant): Boolean = this.dueAt < endOfToday

    companion object {
        val MASTERED_INTERVAL: Duration = Duration.ofDays(60)

        fun reviewed(
            level: ReviewLevel,
            mastered: Boolean,
            at: Instant,
        ): MemoryState = MemoryState(level, mastered, at, at + if (mastered) MASTERED_INTERVAL else level.interval)
    }
}
