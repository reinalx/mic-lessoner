package com.proactivedevs.lessoner.practice

import com.proactivedevs.lessoner.config.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

@IntegrationTest
class PracticeTestListIT : PracticeHistoryApiTest() {
    private fun tests(query: String = "") = get("/api/practice/tests?timeZone=Europe/Madrid$query")

    private fun endedAt(
        testId: String,
        instant: String,
    ) {
        jdbcTemplate.update(
            "update lessoner.practice_test set started_at = ?, ended_at = ? where id = ?",
            Timestamp.from(Instant.parse(instant)),
            Timestamp.from(Instant.parse(instant)),
            UUID.fromString(testId),
        )
    }

    @Test
    fun givenReviews_thenTheyComeByPagesMostRecentFirstWithTheTotals() {
        entry()
        entry()
        val completed = (1..3).map { review() }
        makeDue()
        val abandoned = abandon(answer(start(), questions = 1))["id"].asText()

        val page = tests("&size=3")

        assertThat(page["items"].map { it["id"].asText() }).containsExactly(abandoned, completed[2], completed[1])
        assertThat(page["totalElements"].asInt()).isEqualTo(4)
        assertThat(page["totalPages"].asInt()).isEqualTo(2)
        assertThat(page["abandonedTests"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenAnAbandonedReview_thenItIsScoredOverTheAnsweredOnesAndMatchesItsResult() {
        val wrong = (1..3).map { entry() }.toSet()
        abandon(answer(start(), wrong = setOf(wrong.first()), questions = 2))

        val item = tests()["items"].single()
        val result = get("/api/practice/tests/${item["id"].asText()}/result")

        assertThat(item["status"].asText()).isEqualTo("ABANDONED")
        assertThat(item["questions"].asInt()).isEqualTo(3)
        assertThat(item["answered"].asInt()).isEqualTo(2)
        listOf("status", "finishedAt", "questions", "answered", "scorePercentage", "elapsedMs")
            .forEach { assertThat(item[it]).describedAs(it).isEqualTo(result[it]) }
    }

    @Test
    fun givenReviewsOfTwoMonths_thenEachMonthIsCountedWholeInTheZoneAsked() {
        entry()
        val ids = (1..3).map { review() }
        endedAt(ids[0], "2026-11-30T23:30:00Z")
        endedAt(ids[1], "2026-12-05T10:00:00Z")
        endedAt(ids[2], "2026-11-10T10:00:00Z")

        val page = tests("&size=1")

        assertThat(page["months"].single()["month"].asText()).isEqualTo("2026-12")
        assertThat(page["months"].single()["testCount"].asInt()).isEqualTo(2)
    }

    @Test
    fun givenAReviewInProgressAndOneAbandonedWithoutAnswers_thenNeitherIsListed() {
        entry()
        abandon(start())
        start()

        val page = tests()

        assertThat(page["items"]).isEmpty()
        assertThat(page["months"]).isEmpty()
        assertThat(page["totalElements"].asInt()).isZero()
    }

    @Test
    fun givenADeletedEntry_thenThePastReviewStaysTheSame() {
        val entry = entry()
        entry()
        review()
        val before = tests()["items"]

        delete(entry)

        assertThat(tests()["items"]).isEqualTo(before)
    }

    @Test
    fun givenAZoneThatDoesNotExist_thenItIsABadRequest() {
        val result = client.get("/api/practice/tests?timeZone=Europa/Madrid", session)

        assertThat(result.response.status).isEqualTo(400)
    }
}
