package com.proactivedevs.lessoner.classsessions

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@IntegrationTest
class ClassSessionEntriesIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var client: AuthClient
    private lateinit var session: Cookie
    private val startedAt = Instant.now().minusSeconds(3600)

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.entry where class_session_id is not null")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun entriesOf(
        id: Any,
        session: Cookie? = this.session,
    ) = this.client.get("/api/class-sessions/$id/entries", session)

    private fun insertSession(
        ownerId: String = TestAuth.OWNER_ID,
        endedAt: Instant? = null,
    ): UUID {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            ownerId,
            Timestamp.from(this.startedAt),
            endedAt?.let(Timestamp::from),
        )
        return id
    }

    private fun insertEntry(
        sessionId: UUID?,
        original: String,
        occurredAt: Instant,
        ownerId: String = TestAuth.OWNER_ID,
    ) {
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, class_session_id, " +
                "occurred_at, created_at, updated_at, idempotency_key, request_fingerprint) " +
                "values (?, ?::uuid, ?, 'corrected', ?, ?, ?, ?, ?, ?)",
            UUID.randomUUID(),
            ownerId,
            original,
            sessionId,
            Timestamp.from(occurredAt),
            Timestamp.from(occurredAt),
            Timestamp.from(occurredAt),
            UUID.randomUUID(),
            "a".repeat(64),
        )
    }

    private fun registerEntry(original: String): MvcResult =
        this.client.post(
            "/api/entries",
            this.session,
            """{"originalText": "$original", "correctedText": "corrected"}""",
            headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
        )

    @Test
    fun list_ofAnActiveSession_respondsMostRecentFirstWithCounters() {
        // Given
        val id = insertSession()
        val base = startedAt.plusSeconds(60)
        insertEntry(id, "first", base)
        insertEntry(id, "third", base.plusSeconds(120))
        insertEntry(id, "second", base.plusSeconds(60))

        // When
        val result = entriesOf(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val body = json(result)
        assertThat(body["entries"].map { it["originalText"].asText() }).containsExactly("third", "second", "first")
        assertThat(body["entries"].map { it["classSessionId"].asText() }.toSet()).containsExactly(id.toString())
        assertThat(body["entries"][0]["tags"].isArray).isTrue()
        assertThat(body["errorCount"].asInt()).isEqualTo(3)
        assertThat(body["improvementCount"].asInt()).isZero()
    }

    @Test
    fun list_ofANewSession_respondsEmptyWithZeroCounters() {
        // When
        val body = json(entriesOf(insertSession()))

        // Then
        assertThat(body["entries"]).isEmpty()
        assertThat(body["errorCount"].asInt()).isZero()
        assertThat(body["improvementCount"].asInt()).isZero()
    }

    @Test
    fun list_ofAFinishedSession_respondsOk() {
        // Given
        val id = insertSession(endedAt = Instant.now().minusSeconds(60))
        insertEntry(id, "during the class", startedAt.plusSeconds(60))

        // When
        val result = entriesOf(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["entries"].size()).isEqualTo(1)
    }

    @Test
    fun list_onlyReturnsTheEntriesOfThatSession() {
        // Given
        val id = insertSession(endedAt = Instant.now().minusSeconds(60))
        val other = insertSession()
        insertEntry(id, "mine", startedAt.plusSeconds(60))
        insertEntry(other, "other class", startedAt.plusSeconds(60))
        insertEntry(null, "no class", startedAt.plusSeconds(60))

        // When
        val body = json(entriesOf(id))

        // Then
        assertThat(body["entries"].map { it["originalText"].asText() }).containsExactly("mine")
        assertThat(body["errorCount"].asInt()).isEqualTo(1)
    }

    @Test
    fun list_ofASessionOfAnotherOwner_respondsNotFoundWithoutRevealingEntries() {
        // Given
        val other = UUID.randomUUID().toString()
        val id = insertSession(ownerId = other)
        insertEntry(id, "secret", startedAt.plusSeconds(60), ownerId = other)

        // When
        val result = entriesOf(id)

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
        assertThat(result.response.contentAsString).doesNotContain("secret")
    }

    @Test
    fun list_ofAnUnknownSession_respondsNotFound() {
        // When
        val result = entriesOf(UUID.randomUUID())

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
    }

    @Test
    fun list_withIdThatIsNotAUuid_respondsBadRequest() {
        // When
        val result = entriesOf("abc")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
    }

    @Test
    fun list_withoutSession_respondsUnauthorized() {
        // When
        val result = entriesOf(UUID.randomUUID(), session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun startClassAndRegisterTwoEntries_listsThemInTheClassMostRecentFirst() {
        // Given
        val started = json(this.client.post("/api/class-sessions", this.session, "{}"))
        registerEntry("one")
        registerEntry("two")

        // When
        val body = json(entriesOf(started["id"].asText()))

        // Then
        assertThat(body["entries"].map { it["originalText"].asText() }).containsExactly("two", "one")
        assertThat(body["errorCount"].asInt()).isEqualTo(2)
    }

    @Test
    fun finishAndStartAnotherWhileRegistering_leavesTheEntryInsideTheHoursOfItsClass() {
        // Given
        insertSession()
        val pool = Executors.newFixedThreadPool(2)
        val csrf = this.client.newCsrfCookie()

        // When
        val registered =
            try {
                val start =
                    pool.submit(
                        Callable {
                            this.client.post(
                                "/api/class-sessions",
                                this.session,
                                """{"finishActive": true}""",
                                csrf = csrf,
                            )
                        },
                    )
                val register = pool.submit(Callable { registerEntry("racing") })
                start.get().also { assertThat(it.response.status).isEqualTo(201) }
                json(register.get())
            } finally {
                pool.shutdown()
            }

        // Then
        val classId = UUID.fromString(registered["classSessionId"].asText())
        val occurredAt = Instant.parse(registered["occurredAt"].asText())
        val row =
            this.jdbcTemplate.queryForMap(
                "select started_at, ended_at from lessoner.class_session where id = ?",
                classId,
            )
        assertThat(occurredAt).isAfterOrEqualTo((row["started_at"] as Timestamp).toInstant())
        (row["ended_at"] as Timestamp?)?.let {
            assertThat(occurredAt).isBeforeOrEqualTo(it.toInstant())
        }
    }

    private fun registerTyped(
        original: String,
        type: String,
    ): String =
        json(
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "$original", "correctedText": "corrected", "type": "$type"}""",
                headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            ),
        )["id"].asText()

    @Test
    fun list_ofAClassWithErrorsAndAnImprovement_countsByTypeAndFollowsTypeChanges() {
        // Given
        val active = json(this.client.post("/api/class-sessions", this.session, "{}"))["id"].asText()
        val entries = listOf(registerTyped("a", "ERROR"), registerTyped("b", "ERROR"), registerTyped("c", "ERROR"))
        registerTyped("d", "IMPROVEMENT")

        // When
        val before = json(entriesOf(active))
        this.client.patch(
            "/api/entries/${entries[0]}",
            this.session,
            """{"type": "IMPROVEMENT"}""",
            this.client.newCsrfCookie(),
        )
        val after = json(entriesOf(active))

        // Then
        assertThat(before["errorCount"].asInt()).isEqualTo(3)
        assertThat(before["improvementCount"].asInt()).isEqualTo(1)
        assertThat(after["errorCount"].asInt()).isEqualTo(2)
        assertThat(after["improvementCount"].asInt()).isEqualTo(2)
        assertThat(after["entries"].map { it["type"].asText() }).containsOnly("ERROR", "IMPROVEMENT")
    }
}
