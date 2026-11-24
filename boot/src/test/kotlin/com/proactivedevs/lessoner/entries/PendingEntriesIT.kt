package com.proactivedevs.lessoner.entries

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

@IntegrationTest
class PendingEntriesIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var client: AuthClient
    private lateinit var session: Cookie

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.entry_tag")
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun list(
        query: String = "",
        session: Cookie? = this.session,
    ) = this.client.get("/api/entries$query", session)

    private fun count(session: Cookie? = this.session) = this.client.get("/api/entries/pending/count", session)

    private fun countValue() = json(count())["count"].asLong()

    private fun texts(query: String) = json(list(query))["items"].map { it["originalText"].asText() }

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun register(
        original: String,
        extra: String = "",
    ): JsonNode =
        json(
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "$original", "correctedText": "corrected"$extra}""",
                headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            ),
        )

    private fun edit(
        entry: JsonNode,
        body: String,
    ) = this.client.patch("/api/entries/${entry["id"].asText()}", this.session, body)

    private fun registerFourCases() {
        val grammar = tagId("Gramática")
        register("no explanation", ",\"tagIds\": [\"$grammar\"]")
        register("no tags", ",\"explanation\": \"why\"")
        register("neither")
        register("complete", ",\"explanation\": \"why\",\"tagIds\": [\"$grammar\"]")
    }

    private fun insertEntry(
        original: String,
        ownerId: String,
        sessionId: UUID? = null,
    ) {
        val at = Timestamp.from(Instant.parse("2026-10-14T10:00:00Z"))
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, class_session_id, " +
                "occurred_at, created_at, updated_at, idempotency_key, request_fingerprint) " +
                "values (?, ?::uuid, ?, 'corrected', ?, ?, ?, ?, ?, ?)",
            UUID.randomUUID(),
            ownerId,
            original,
            sessionId,
            at,
            at,
            at,
            UUID.randomUUID(),
            "a".repeat(64),
        )
    }

    private fun insertSession(endedAt: Instant?): UUID {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            TestAuth.OWNER_ID,
            Timestamp.from(Instant.parse("2026-10-14T09:00:00Z")),
            endedAt?.let(Timestamp::from),
        )
        return id
    }

    @Test
    fun pending_inTheFourCases_filtersAndCountsOnlyTheIncompleteOnes() {
        // Given
        registerFourCases()

        // When / Then
        assertThat(texts("?pending=true")).containsExactlyInAnyOrder("no explanation", "no tags", "neither")
        assertThat(texts("?pending=false")).containsExactly("complete")
        assertThat(texts("")).hasSize(4)
        assertThat(countValue()).isEqualTo(3)
    }

    @Test
    fun pending_ofFinishedActiveAndNoClass_includesAllOfThem() {
        // Given
        insertEntry("finished", TestAuth.OWNER_ID, insertSession(Instant.parse("2026-10-14T11:00:00Z")))
        insertEntry("active", TestAuth.OWNER_ID, insertSession(null))
        insertEntry("without class", TestAuth.OWNER_ID)

        // When / Then
        assertThat(texts("?pending=true")).containsExactlyInAnyOrder("finished", "active", "without class")
        assertThat(countValue()).isEqualTo(3)
    }

    @Test
    fun pending_ofSeveralPages_neitherRepeatsNorLosesAny() {
        // Given
        repeat(45) { register("entry $it") }

        // When
        val pages = (0..2).map { json(list("?pending=true&page=$it&size=20")) }

        // Then
        assertThat(
            pages.flatMap { page ->
                page["items"].map { it["id"].asText() }
            },
        ).doesNotHaveDuplicates().hasSize(45)
        assertThat(pages.map { it["totalElements"].asInt() }).containsOnly(45)
        assertThat(pages.map { it["totalPages"].asInt() }).containsOnly(3)
    }

    @Test
    fun pending_whenEverythingIsComplete_respondsEmptyAndZero() {
        // Given
        register("complete", ",\"explanation\": \"why\",\"tagIds\": [\"${tagId("Gramática")}\"]")

        // When
        val body = json(list("?pending=true"))

        // Then
        assertThat(body["items"]).isEmpty()
        assertThat(body["totalElements"].asInt()).isZero()
        assertThat(body["totalPages"].asInt()).isZero()
        assertThat(countValue()).isZero()
    }

    @Test
    fun pending_ofAnotherOwner_isNeitherListedNorCounted() {
        // Given
        register("mine")
        insertEntry("theirs", UUID.randomUUID().toString())

        // When / Then
        assertThat(texts("?pending=true")).containsExactly("mine")
        assertThat(countValue()).isEqualTo(1)
    }

    @Test
    fun pending_whenCompletedByEditing_leavesTheFilterAndLowersTheCount() {
        // Given
        val entry = register("to complete")
        assertThat(countValue()).isEqualTo(1)

        // When
        val edited = edit(entry, """{"explanation": "why", "tagIds": ["${tagId("Gramática")}"]}""")

        // Then
        assertThat(edited.response.status).isEqualTo(200)
        assertThat(texts("?pending=true")).isEmpty()
        assertThat(countValue()).isZero()
    }

    @Test
    fun pending_whenTagsAreRemoved_comesBackToTheFilterAndRaisesTheCount() {
        // Given
        val entry = register("complete", ",\"explanation\": \"why\",\"tagIds\": [\"${tagId("Gramática")}\"]")
        assertThat(countValue()).isZero()

        // When
        edit(entry, """{"tagIds": []}""")

        // Then
        assertThat(texts("?pending=true")).containsExactly("complete")
        assertThat(countValue()).isEqualTo(1)
    }

    @Test
    fun pending_field_filter_andCountAlwaysAgree() {
        // Given
        registerFourCases()

        // When
        val items = json(list())["items"]
        val pendingIds = json(list("?pending=true"))["items"].map { it["id"].asText() }.toSet()

        // Then
        items.forEach { assertThat(it["id"].asText() in pendingIds).isEqualTo(it["pending"].asBoolean()) }
        assertThat(countValue()).isEqualTo(json(list("?pending=true"))["totalElements"].asLong())
    }

    @Test
    fun pending_withoutTheParameter_respondsAllTheEntries() {
        // Given
        registerFourCases()

        // When / Then
        assertThat(json(list())["totalElements"].asInt()).isEqualTo(4)
    }

    @Test
    fun pending_withANonBooleanValue_respondsBadRequest() {
        // When
        val result = list("?pending=quizas")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
    }

    @Test
    fun count_withoutSession_respondsUnauthorized() {
        // When / Then
        assertThat(count(session = null).response.status).isEqualTo(401)
    }
}
