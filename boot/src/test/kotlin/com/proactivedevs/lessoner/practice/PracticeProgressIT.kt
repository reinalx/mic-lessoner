package com.proactivedevs.lessoner.practice

import com.proactivedevs.lessoner.config.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

@IntegrationTest
class PracticeProgressIT : PracticeHistoryApiTest() {
    @Test
    fun givenEntriesInEveryState_thenEachOneCountsOnce() {
        repeat(2) { entry() }
        repeat(3) { reviewState(entry(), level = 1) }
        reviewState(entry(), level = 3)
        reviewState(entry(), level = 5, masteredAt = now)
        reviewState(entry(otherOwner), level = 5, masteredAt = now)

        val progress = progress()

        assertThat(progress["newEntries"].asInt()).isEqualTo(2)
        assertThat(progress["levels"].map { it["level"].asInt() }).containsExactly(1, 2, 3, 4, 5)
        assertThat(progress["levels"].map { it["entries"].asInt() }).containsExactly(3, 0, 1, 0, 0)
        assertThat(progress["masteredEntries"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenNoReview_thenThereAreNoResultsNorLists() {
        repeat(3) { entry() }

        val progress = progress()

        assertThat(progress["newEntries"].asInt()).isEqualTo(3)
        assertThat(progress["levels"].map { it["entries"].asInt() }).containsOnly(0)
        assertThat(progress["results"].isNull).isTrue()
        assertThat(progress["topStruggling"]).isEmpty()
        assertThat(progress["lastTests"]).isEmpty()
        assertThat(progress["strugglingEntries"].asInt()).isZero()
        assertThat(progress["finishedTests"].asInt()).isZero()
    }

    @Test
    fun givenADeletedMasteredEntry_thenItLeavesUntilItIsRestored() {
        val mastered = reviewState(entry(), level = 5, masteredAt = now)

        delete(mastered)
        assertThat(progress()["masteredEntries"].asInt()).isZero()
        client.post("/api/entries/${mastered.id.value}/restore", session, "")

        assertThat(progress()["masteredEntries"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenTwoReviews_thenTheScoreIsOverAllTheirQuestions() {
        val first = entry()
        review()
        delete(first)
        val wrong = (1..3).map { entry() }.toSet()
        entry()
        review(wrong)

        val results = progress()["results"]

        assertThat(results["completedTests"].asInt()).isEqualTo(2)
        assertThat(results["scorePercentage"].asInt()).isEqualTo(40)
        assertThat(results["tests"].map { it["scorePercentage"].asInt() }).containsExactly(100, 25)
    }

    @Test
    fun givenMoreThanTenReviewsAndAbandonedOnes_thenResultsHoldTheLastTenCompleted() {
        entry()
        entry()
        val completed = (1..12).map { review() }
        repeat(2) {
            makeDue()
            abandon(answer(start(), questions = 1))
        }

        val progress = progress()

        assertThat(progress["results"]["completedTests"].asInt()).isEqualTo(12)
        assertThat(progress["results"]["tests"].map { it["id"].asText() }).isEqualTo(completed.takeLast(10))
        assertThat(progress["finishedTests"].asInt()).isEqualTo(14)
        assertThat(progress["lastTests"]).hasSize(3)
        assertThat(progress["lastTests"].map { it["status"].asText() })
            .containsExactly("ABANDONED", "ABANDONED", "COMPLETED")
    }

    @Test
    fun givenOneCompletedAndOneAbandonedReview_thenThereAreNoResults() {
        entry()
        entry()
        review()
        makeDue()
        abandon(answer(start(), questions = 1))

        val progress = progress()

        assertThat(progress["results"].isNull).isTrue()
        assertThat(progress["lastTests"]).hasSize(2)
    }

    @Test
    fun givenNoSession_thenTheThreeQueriesAreUnauthorized() {
        listOf(
            "/api/practice/progress",
            "/api/practice/tests?timeZone=Europe/Madrid",
            "/api/practice/entries?filter=MASTERED",
        ).forEach { assertThat(client.get(it, null).response.status).describedAs(it).isEqualTo(401) }
    }
}
