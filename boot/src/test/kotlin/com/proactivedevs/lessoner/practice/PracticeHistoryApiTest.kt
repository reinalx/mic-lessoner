package com.proactivedevs.lessoner.practice

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.config.AuthClient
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
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

abstract class PracticeHistoryApiTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    protected lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    protected lateinit var client: AuthClient
    protected lateinit var session: Cookie

    protected val owner = OwnerId(UUID.fromString(TestAuth.OWNER_ID))
    protected val otherOwner = OwnerId(UUID.randomUUID())
    protected val now: Instant = Instant.now().truncatedTo(ChronoUnit.MICROS)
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

    protected fun entry(
        ownerId: OwnerId = this.owner,
        original: String = this.original,
        corrected: String = this.corrected,
    ): Entry =
        Entry
            .register(
                ownerId,
                EntryText.of(original),
                EntryText.of(corrected),
                null,
                emptySet(),
                null,
                this.now.minus(Duration.ofDays(10)),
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

    protected fun reviewState(
        entry: Entry,
        level: Int,
        lapses: Int = 0,
        hits: Int = 0,
        masteredAt: Instant? = null,
        reviewedAt: Instant = this.now.minus(Duration.ofDays(90)),
    ): Entry {
        this.jdbcTemplate.update(
            "insert into lessoner.review_item " +
                "(entry_id, owner_id, level, mastered, reviewed_at, due_at, lapses, hits, mastered_at) " +
                "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            entry.id.value,
            entry.ownerId.value,
            level,
            masteredAt != null,
            Timestamp.from(reviewedAt),
            Timestamp.from(reviewedAt.plus(Duration.ofDays(1))),
            lapses,
            hits,
            masteredAt?.let(Timestamp::from),
        )
        return entry
    }

    protected fun makeDue() {
        this.jdbcTemplate.update(
            "update lessoner.review_item " +
                "set reviewed_at = reviewed_at - interval '90 days', due_at = due_at - interval '90 days'",
        )
    }

    protected fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsByteArray)

    protected fun ok(
        result: MvcResult,
        status: Int = 200,
    ): JsonNode {
        assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(status)
        return json(result)
    }

    protected fun get(path: String) = ok(this.client.get(path, this.session))

    protected fun progress() = get("/api/practice/progress")

    protected fun detail(entry: Entry) = get("/api/entries/${entry.id.value}")

    protected fun delete(entry: Entry) {
        val result = this.client.delete("/api/entries/${entry.id.value}", this.session)
        assertThat(result.response.status).isEqualTo(204)
    }

    protected fun JsonNode.ids(field: String = "entryId") = map { UUID.fromString(it[field].asText()) }

    protected fun start() =
        ok(this.client.post("/api/practice/tests", this.session, """{"timeZone": "Europe/Madrid"}"""), 201)

    protected fun abandon(test: JsonNode) =
        ok(this.client.post("/api/practice/tests/${test["id"].asText()}/abandon", this.session, ""))

    protected fun answer(
        test: JsonNode,
        wrong: Set<Entry> = emptySet(),
        questions: Int = Int.MAX_VALUE,
    ): JsonNode {
        var current = test
        var answered = 0
        while (!current["currentQuestion"].isNull && answered < questions) {
            val entryId = currentEntry(current)
            current = respond(current, right = wrong.none { it.id.value == entryId })
            answered++
        }
        return current
    }

    protected fun review(wrong: Set<Entry> = emptySet()): String {
        makeDue()
        return answer(start(), wrong)["id"].asText()
    }

    protected fun send(
        test: JsonNode,
        step: String,
        vararg response: String,
    ): JsonNode =
        ok(
            this.client.post(
                "/api/practice/tests/${test["id"].asText()}/questions/" +
                    "${test["currentQuestion"]["id"].asText()}/answers",
                this.session,
                this.objectMapper.writeValueAsString(
                    mapOf("step" to step, "response" to response.toList(), "elapsedMs" to 1000),
                ),
            ),
        )["test"]

    private fun currentEntry(test: JsonNode): UUID =
        this.jdbcTemplate.queryForObject(
            "select entry_id from lessoner.practice_question where id = ?",
            UUID::class.java,
            UUID.fromString(test["currentQuestion"]["id"].asText()),
        )!!

    private fun respond(
        test: JsonNode,
        right: Boolean,
    ): JsonNode {
        val exercise = test["currentQuestion"]["exercise"]
        return when {
            exercise["kind"].asText() == "CHOOSE_CORRECT" ->
                send(test, "CHOOSE", if (right) this.corrected else this.original)
            exercise["mode"].asText() != "WRITE" -> {
                val options = exercise["gaps"][0]["options"].map { it.asText() }
                send(test, "CHOOSE", options.first { (it == "went") == right })
            }
            right -> send(test, "WRITE", "went")
            else -> send(send(test, "WRITE", "goed"), "SOLUTION")
        }
    }
}
