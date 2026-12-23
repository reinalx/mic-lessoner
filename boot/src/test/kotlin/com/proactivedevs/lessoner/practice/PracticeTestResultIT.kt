package com.proactivedevs.lessoner.practice

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@IntegrationTest
class PracticeTestResultIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var client: AuthClient
    private lateinit var session: Cookie

    private val owner = OwnerId(UUID.fromString(TestAuth.OWNER_ID))
    private val now = Instant.now().truncatedTo(ChronoUnit.MICROS)
    private val original = "Yesterday I have gone to the supermarket."
    private val corrected = "Yesterday I went to the supermarket."

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.practice_test")
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun entry(daysAgo: Long = 10): Entry =
        Entry
            .register(
                this.owner,
                EntryText.of(this.original),
                EntryText.of(this.corrected),
                null,
                emptySet(),
                null,
                this.now.minus(Duration.ofDays(daysAgo)),
                type = EntryType.ERROR,
            ).also {
                this.transactionTemplate.executeWithoutResult { _ ->
                    this.entryRepository.insertIfAbsent(
                        it,
                        IdempotencyKey(UUID.randomUUID()),
                        RequestFingerprint.of(it.id.value.toString()),
                    )
                }
            }

    private fun reviewed(
        level: Int,
        mastered: Boolean = false,
    ): Entry =
        entry().also {
            val dueAt = this.now.minusSeconds(1)
            this.jdbcTemplate.update(
                "insert into lessoner.review_item " +
                    "(entry_id, owner_id, level, mastered, reviewed_at, due_at, mastered_at) " +
                    "values (?, ?, ?, ?, ?, ?, ?)",
                it.id.value,
                it.ownerId.value,
                level,
                mastered,
                Timestamp.from(dueAt.minus(Duration.ofDays(1))),
                Timestamp.from(dueAt),
                Timestamp.from(dueAt.minus(Duration.ofDays(1))).takeIf { mastered },
            )
        }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsByteArray)

    private fun ok(
        result: MvcResult,
        status: Int = 200,
    ): JsonNode {
        assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(status)
        return json(result)
    }

    private fun start() =
        ok(this.client.post("/api/practice/tests", this.session, """{"timeZone": "Europe/Madrid"}"""), 201)

    private fun abandon(test: JsonNode) =
        ok(this.client.post("/api/practice/tests/${test.id()}/abandon", this.session, ""))

    private fun resultOf(testId: String) = this.client.get("/api/practice/tests/$testId/result", this.session)

    private fun result(test: JsonNode) = ok(resultOf(test.id()))

    private fun assertNoResult(
        testId: String,
        code: String = "PRACTICE_RESULT_NOT_FOUND",
    ) {
        assertThat(ok(resultOf(testId), 404)["code"].asText()).isEqualTo(code)
    }

    private fun JsonNode.id() = this["id"].asText()

    private fun JsonNode.texts() = map { it.asText() }

    private fun JsonNode.answerOf(entry: Entry) =
        this["answers"].single { it["entryId"].asText() == entry.id.value.toString() }

    private fun currentEntry(test: JsonNode): UUID =
        this.jdbcTemplate.queryForObject(
            "select entry_id from lessoner.practice_question where id = ?",
            UUID::class.java,
            UUID.fromString(test["currentQuestion"]["id"].asText()),
        )!!

    private fun send(
        test: JsonNode,
        step: String,
        vararg response: String,
        elapsedMs: Int = 1000,
    ): JsonNode =
        ok(
            this.client.post(
                "/api/practice/tests/${test.id()}/questions/${test["currentQuestion"]["id"].asText()}/answers",
                this.session,
                this.objectMapper.writeValueAsString(
                    mapOf("step" to step, "response" to response.toList(), "elapsedMs" to elapsedMs),
                ),
            ),
        )["test"]

    private fun respond(
        test: JsonNode,
        right: Boolean,
        elapsedMs: Int = 1000,
    ): JsonNode {
        val exercise = test["currentQuestion"]["exercise"]
        return when {
            exercise["kind"].asText() == "CHOOSE_CORRECT" ->
                send(test, "CHOOSE", if (right) this.corrected else this.original, elapsedMs = elapsedMs)
            exercise["mode"].asText() != "WRITE" -> {
                val option = exercise["gaps"][0]["options"].texts().first { (it == "went") == right }
                send(test, "CHOOSE", option, elapsedMs = elapsedMs)
            }
            right -> send(test, "WRITE", "went", elapsedMs = elapsedMs)
            else -> send(send(test, "WRITE", "goed", elapsedMs = 0), "SOLUTION", elapsedMs = elapsedMs)
        }
    }

    private fun answerAll(
        test: JsonNode,
        wrong: Set<Entry> = emptySet(),
    ): JsonNode {
        var current = test
        while (!current["currentQuestion"].isNull) {
            val entryId = currentEntry(current)
            current = respond(current, right = wrong.none { it.id.value == entryId })
        }
        return current
    }

    private fun delete(entry: Entry) {
        val status =
            this.client
                .delete("/api/entries/${entry.id.value}", this.session)
                .response.status
        assertThat(status).isEqualTo(204)
    }

    @Test
    fun givenACompletedReview_whenItsResultIsRead_thenItHasTheTotalsAndTheAnswersInOrder() {
        repeat(3) { entry() }
        var test = start()
        test = respond(test, right = true, elapsedMs = 11_000)
        test = respond(test, right = false, elapsedMs = 4_000)
        test = respond(test, right = true, elapsedMs = 1_000)

        val result = result(test)

        assertThat(result["status"].asText()).isEqualTo("COMPLETED")
        assertThat(listOf("questions", "answered", "correct", "correctWithHint", "wrong").map { result[it].asInt() })
            .containsExactly(3, 3, 2, 0, 1)
        assertThat(result["scorePercentage"].asInt()).isEqualTo(67)
        assertThat(result["perfect"].asBoolean()).isFalse()
        assertThat(result["elapsedMs"].asLong()).isEqualTo(16_000)
        assertThat(result["finishedAt"].asText()).isNotBlank()
        assertThat(result["answers"].map { it["grade"].asText() }).containsExactly("CORRECT", "WRONG", "CORRECT")
        assertThat(result["answers"].map { it["sentence"].asText() }).containsOnly(this.corrected)
    }

    @Test
    fun givenEverythingRight_whenItsResultIsRead_thenItIsPerfect() {
        repeat(2) { entry() }

        val result = result(answerAll(start()))

        assertThat(result["scorePercentage"].asInt()).isEqualTo(100)
        assertThat(result["perfect"].asBoolean()).isTrue()
    }

    @Test
    fun givenAnOpenOrUnansweredReview_whenItsResultIsRead_thenThereIsNone() {
        repeat(3) { entry() }
        var test = start()
        assertNoResult(test.id())
        test = respond(test, right = true)
        assertNoResult(test.id())
        abandon(test)

        val unanswered = start()
        abandon(unanswered)

        assertNoResult(unanswered.id())
    }

    @Test
    fun givenAnAbandonedReviewWithAHalfAnsweredQuestion_whenItsResultIsRead_thenOnlyTheAnsweredOnesCount() {
        repeat(3) { reviewed(level = 4) }
        var test = respond(start(), right = true)
        send(test, "WRITE", "goed")
        abandon(test)

        val result = result(test)

        assertThat(result["status"].asText()).isEqualTo("ABANDONED")
        assertThat(result["questions"].asInt()).isEqualTo(3)
        assertThat(result["answered"].asInt()).isEqualTo(1)
        assertThat(result["answers"]).hasSize(1)
        assertThat(result["perfect"].asBoolean()).isFalse()
    }

    @Test
    fun givenASkippedQuestion_whenItsResultIsRead_thenItIsNotThere() {
        repeat(3) { entry() }
        var test = start()
        val asked = currentEntry(test)
        this.client.patch(
            "/api/entries/$asked",
            this.session,
            """{"correctedText": "Yesterday I went to the market."}""",
        )
        test = ok(this.client.get("/api/practice/tests/${test.id()}", this.session))

        val result = result(answerAll(test))

        assertThat(result["questions"].asInt()).isEqualTo(2)
        assertThat(result["answered"].asInt()).isEqualTo(2)
        assertThat(result["answers"].map { it["entryId"].asText() }).doesNotContain(asked.toString())
    }

    @Test
    fun givenTheSolutionWasAskedFor_whenItsResultIsRead_thenTheResponseIsWhatWasWritten() {
        reviewed(level = 4)
        var test = start()
        test = send(test, "WRITE", "goed")
        test = send(test, "SOLUTION")

        val answer = result(test)["answers"].single()

        assertThat(answer["grade"].asText()).isEqualTo("WRONG")
        assertThat(answer["response"].texts()).containsExactly("goed")
        assertThat(answer["changes"].map { it["start"].asInt() to it["end"].asInt() }).containsExactly(12 to 16)
    }

    @Test
    fun givenEntriesAtDifferentLevels_whenAnswered_thenItSaysWhichBecameMasteredAndWhichStartAgain() {
        val almost = reviewed(level = 5)
        val already = reviewed(level = 5, mastered = true)
        val second = reviewed(level = 2)
        val forgotten = reviewed(level = 5, mastered = true)
        val first = reviewed(level = 1)
        val new = entry()

        val result = result(answerAll(start(), wrong = setOf(second, forgotten, first, new)))

        val flags =
            listOf(almost, already, second, forgotten, first, new).map {
                result.answerOf(it).let { answer -> answer["mastered"].asBoolean() to answer["restarted"].asBoolean() }
            }
        assertThat(flags).containsExactly(
            true to false,
            false to false,
            false to true,
            false to true,
            false to false,
            false to false,
        )
        assertThat(result["wrong"].asInt()).isEqualTo(4)
    }

    @Test
    fun givenAFinishedReview_whenItsEntriesChangeLater_thenTheResultStaysAsItWas() {
        val kept = reviewed(level = 5)
        val test = answerAll(start())
        val before = result(test)

        this.jdbcTemplate.update(
            "update lessoner.review_item " +
                "set reviewed_at = reviewed_at - interval '90 days', due_at = now() - interval '1 day'",
        )
        answerAll(start(), wrong = setOf(kept))
        assertThat(result(test)).isEqualTo(before)

        ok(
            this.client.patch(
                "/api/entries/${kept.id.value}",
                this.session,
                """{"correctedText": "Yesterday I went to the market."}""",
            ),
        )
        assertThat(result(test)).isEqualTo(before)
    }

    @Test
    fun givenAnAnsweredEntry_whenItIsDeletedRestoredAndPurged_thenOnlyItsLinkChanges() {
        val first = entry()
        val second = entry(daysAgo = 5)
        val test = answerAll(start())
        val before = result(test)

        delete(first)
        val deleted = result(test)

        assertThat(deleted["answers"].size()).isEqualTo(2)
        assertThat(deleted["answers"].count { it["entryId"].isNull }).isEqualTo(1)
        assertThat(deleted["answers"].map { it["response"] }).isEqualTo(before["answers"].map { it["response"] })

        this.client.post("/api/entries/${first.id.value}/restore", this.session, "")
        assertThat(result(test)).isEqualTo(before)

        delete(first)
        delete(second)

        assertThat(
            this.jdbcTemplate.queryForObject("select count(*) from lessoner.entry", Int::class.java),
        ).isEqualTo(1)
        val purged = result(test)
        assertThat(purged["answers"].map { it["entryId"].isNull }).containsExactly(true, true)
        assertThat(purged["answers"].map { it["sentence"].asText() }).containsOnly(this.corrected)
    }

    @Test
    fun givenNoSessionOrAnotherOwnersReview_whenItsResultIsRead_thenItIsRefused() {
        entry()
        val test = answerAll(start())

        val anonymous =
            this.mockMvc
                .perform(
                    get("/api/practice/tests/${test.id()}/result"),
                ).andReturn()
        assertThat(anonymous.response.status).isEqualTo(401)

        this.jdbcTemplate.update("update lessoner.practice_test set owner_id = ?", UUID.randomUUID())
        assertNoResult(test.id(), "PRACTICE_TEST_NOT_FOUND")
    }
}
