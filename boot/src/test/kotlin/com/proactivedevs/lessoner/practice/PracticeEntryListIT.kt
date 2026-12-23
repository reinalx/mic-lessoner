package com.proactivedevs.lessoner.practice

import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.Entry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

@IntegrationTest
class PracticeEntryListIT : PracticeHistoryApiTest() {
    private fun struggling(query: String = "") = get("/api/practice/entries?filter=STRUGGLING$query")

    private fun mastered() = get("/api/practice/entries?filter=MASTERED")

    private fun assertStruggling(vararg entries: Entry) {
        assertThat(struggling()["items"].ids()).containsExactly(*entries.map { it.id.value }.toTypedArray())
    }

    @Test
    fun givenTwoFailuresWithoutLeavingLevelOne_thenItStruggles() {
        val entry = entry()
        review(setOf(entry))
        assertStruggling()

        review(setOf(entry))

        assertStruggling(entry)
        assertThat(struggling()["items"].single()["review"]["wrongAnswers"].asInt()).isEqualTo(2)
        assertThat(progress()["topStruggling"].ids()).containsExactly(entry.id.value)
    }

    @Test
    fun givenAFailedEntry_whenItReachesLevelFourAndFailsAgain_thenItLeavesAndComesBack() {
        val entry = reviewState(entry(), level = 3, lapses = 3)

        review()
        assertStruggling()
        review(setOf(entry))

        assertStruggling(entry)
        assertThat(struggling()["items"].single()["review"]["wrongAnswers"].asInt()).isEqualTo(4)
    }

    @Test
    fun givenStrugglingEntries_thenTheMostFailedAndThenTheMostRecentComeFirst() {
        val two = reviewState(entry(), level = 1, lapses = 2)
        val five = reviewState(entry(), level = 2, lapses = 5)
        val older = reviewState(entry(), level = 3, lapses = 3, reviewedAt = now.minus(Duration.ofDays(20)))
        val newer = reviewState(entry(), level = 3, lapses = 3, reviewedAt = now.minus(Duration.ofDays(2)))
        reviewState(entry(otherOwner), level = 1, lapses = 9)

        assertStruggling(five, newer, older, two)
        assertThat(progress()["topStruggling"].ids()).containsExactly(five.id.value, newer.id.value, older.id.value)
        assertThat(progress()["strugglingEntries"].asInt()).isEqualTo(4)
    }

    @Test
    fun givenAStrugglingEntry_whenItsSentenceIsEdited_thenItIsNewAgain() {
        val entry = reviewState(entry(), level = 1, lapses = 2)

        client.patch("/api/entries/${entry.id.value}", session, """{"correctedText": "I went yesterday."}""")

        assertStruggling()
        assertThat(progress()["newEntries"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenAnEntryFailedRightWithTheHintAndRight_thenItsCountersSayIt() {
        val entry = reviewState(entry(), level = 3)
        send(send(start(), "WRITE", "goed"), "SOLUTION")
        reviewAgainAtWritingLevel()
        send(send(start(), "WRITE", "goed"), "HINT", "went")
        reviewAgainAtWritingLevel()

        send(start(), "WRITE", "went")

        val review = detail(entry)["review"]
        assertThat(review["wrongAnswers"].asInt()).isEqualTo(1)
        assertThat(review["correctAnswers"].asInt()).isEqualTo(2)
    }

    private fun reviewAgainAtWritingLevel() {
        makeDue()
        jdbcTemplate.update("update lessoner.review_item set level = 3, writing_failure_streak = 0")
    }

    @Test
    fun givenAFailureAndAnAbandonedReview_thenTheFailureCounts() {
        val entries = setOf(entry(), entry())

        abandon(answer(start(), wrong = entries, questions = 1))

        assertThat(entries.mapNotNull { detail(it)["review"]["wrongAnswers"]?.asInt() }).containsExactly(1)
    }

    @Test
    fun givenMasteredEntries_thenTheLatestMasteredComesFirst() {
        val older = reviewState(entry(), level = 5, masteredAt = now.minus(Duration.ofDays(20)))
        val newer = reviewState(entry(), level = 5, masteredAt = now.minus(Duration.ofDays(6)))
        reviewState(entry(otherOwner), level = 5, masteredAt = now)

        assertThat(mastered()["items"].ids()).containsExactly(newer.id.value, older.id.value)
    }

    @Test
    fun givenAMasteredEntry_whenRightAtItsCheck_thenItKeepsItsDateAndComesBackInSixtyDays() {
        val masteredAt = now.minus(Duration.ofDays(60)).truncatedTo(ChronoUnit.SECONDS)
        reviewState(entry(), level = 5, masteredAt = masteredAt, reviewedAt = masteredAt)

        answer(start())

        val review = mastered()["items"].single()["review"]
        assertThat(OffsetDateTime.parse(review["masteredAt"].asText()).toInstant()).isEqualTo(masteredAt)
        assertThat(OffsetDateTime.parse(review["dueAt"].asText()).toInstant())
            .isAfter(now.plus(Duration.ofDays(59)))
    }

    @Test
    fun givenAMasteredEntry_whenFailed_thenItLeavesTheList() {
        val entry = reviewState(entry(), level = 5, masteredAt = now.minus(Duration.ofDays(60)))

        answer(start(), wrong = setOf(entry))

        assertThat(mastered()["items"]).isEmpty()
        val review = detail(entry)["review"]
        assertThat(review["mastered"].asBoolean()).isFalse()
        assertThat(review["level"].asInt()).isEqualTo(1)
        assertThat(review["masteredAt"].isNull).isTrue()
    }

    @Test
    fun givenAListedEntry_thenItBringsTheCorrectedSentenceAndWhatChanged() {
        reviewState(entry(original = "I have 30 years", corrected = "I am 30 years old"), level = 1, lapses = 2)

        val item = struggling()["items"].single()

        assertThat(item["sentence"].asText()).isEqualTo("I am 30 years old")
        assertThat(item["changes"].map { "I am 30 years old".substring(it["start"].asInt(), it["end"].asInt()) })
            .containsExactly("am", "old")
    }

    @Test
    fun givenAPageBeyondTheLast_thenItIsEmptyWithTheTotals() {
        repeat(7) { reviewState(entry(), level = 1, lapses = 2) }

        val page = struggling("&page=3")

        assertThat(page["items"]).isEmpty()
        assertThat(page["totalElements"].asInt()).isEqualTo(7)
    }

    @Test
    fun givenAMissingOrUnknownFilter_thenItIsABadRequest() {
        listOf("/api/practice/entries", "/api/practice/entries?filter=ALL").forEach {
            assertThat(client.get(it, session).response.status).describedAs(it).isEqualTo(400)
        }
    }
}
