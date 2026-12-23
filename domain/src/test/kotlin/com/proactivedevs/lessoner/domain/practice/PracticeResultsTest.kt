package com.proactivedevs.lessoner.domain.practice

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class PracticeResultsTest {
    private fun overview(
        answered: Int,
        wrong: Int,
        finishedAt: Instant = PracticeFixtures.NOW,
    ) = PracticeTestOverview(
        PracticeTestId.new(),
        PracticeTestStatus.COMPLETED,
        finishedAt,
        answered,
        answered,
        wrong,
        Duration.ofSeconds(60),
    )

    @Test
    fun givenFiveRightOfSeven_thenTheScoreIsRounded() {
        assertThat(overview(answered = 7, wrong = 2).scorePercentage).isEqualTo(71)
    }

    @Test
    fun givenReviewsOfDifferentSize_thenTheScoreIsOverAllTheQuestions() {
        val results = PracticeResults.of(2, listOf(overview(answered = 10, wrong = 0), overview(20, 15)))

        assertThat(results?.scorePercentage).isEqualTo(50)
    }

    @Test
    fun givenTheLatestReviews_thenTheyComeOldestFirst() {
        val latest = overview(10, 0, PracticeFixtures.NOW)
        val older = overview(10, 0, PracticeFixtures.NOW.minusSeconds(86_400))

        val results = PracticeResults.of(12, listOf(latest, older))

        assertThat(results?.completedTests).isEqualTo(12)
        assertThat(results?.tests).containsExactly(older, latest)
    }

    @Test
    fun givenLessThanTwoCompletedReviews_thenThereAreNoResults() {
        assertThat(PracticeResults.of(0, emptyList())).isNull()
        assertThat(PracticeResults.of(1, listOf(overview(10, 0)))).isNull()
    }
}
