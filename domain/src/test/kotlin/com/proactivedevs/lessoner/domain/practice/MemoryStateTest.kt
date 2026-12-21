package com.proactivedevs.lessoner.domain.practice

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class MemoryStateTest {
    private val reviewedAt = Instant.parse("2026-12-10T17:00:00Z")
    private val startOfTomorrow = Instant.parse("2026-12-12T23:00:00Z")

    @Test
    fun givenLevelTwo_whenReviewed_thenItIsDueThreeDaysLater() {
        val state = MemoryState.reviewed(ReviewLevel(2), mastered = false, at = reviewedAt)

        assertThat(state.reviewedAt).isEqualTo(reviewedAt)
        assertThat(state.dueAt).isEqualTo(Instant.parse("2026-12-13T17:00:00Z"))
    }

    @Test
    fun givenAMasteredEntry_whenReviewed_thenItIsDueSixtyDaysLater() {
        val state = MemoryState.reviewed(ReviewLevel.LAST, mastered = true, at = reviewedAt)

        assertThat(state.dueAt).isEqualTo(Instant.parse("2027-02-08T17:00:00Z"))
    }

    @Test
    fun givenADueDateBeforeTheEndOfToday_whenIsDue_thenItIsDue() {
        val state = MemoryState(ReviewLevel.FIRST, false, reviewedAt, startOfTomorrow.minusSeconds(1))

        assertThat(state.isDue(startOfTomorrow)).isTrue()
    }

    @Test
    fun givenADueDateAtTheEndOfToday_whenIsDue_thenItIsNotDue() {
        val state = MemoryState(ReviewLevel.FIRST, false, reviewedAt, startOfTomorrow)

        assertThat(state.isDue(startOfTomorrow)).isFalse()
    }

    @Test
    fun givenAnOverdueEntry_whenIsDue_thenItIsStillDue() {
        val state = MemoryState.reviewed(ReviewLevel.FIRST, mastered = false, at = reviewedAt)

        assertThat(state.isDue(Instant.parse("2026-12-20T23:00:00Z"))).isTrue()
    }
}
