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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

@IntegrationTest
class EntryListIT {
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

    private fun texts(body: JsonNode) = body["items"].map { it["originalText"].asText() }

    private fun insertEntry(
        original: String,
        occurredAt: Instant,
        ownerId: String = TestAuth.OWNER_ID,
        sessionId: UUID? = null,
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

    private fun insertSession(endedAt: Instant? = null): UUID {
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

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun register(
        original: String,
        extra: String = "",
    ): MvcResult =
        this.client.post(
            "/api/entries",
            this.session,
            """{"originalText": "$original", "correctedText": "corrected"$extra}""",
            headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
        )

    @Test
    fun list_ofEntriesInFinishedActiveAndNoClass_respondsAllOfThem() {
        // Given
        val at = Instant.parse("2026-10-14T10:00:00Z")
        val finished = insertSession(endedAt = at.plusSeconds(3600))
        insertEntry("finished 1", at, sessionId = finished)
        insertEntry("finished 2", at.plusSeconds(60), sessionId = finished)
        insertEntry("active", at.plusSeconds(120), sessionId = insertSession())
        insertEntry("without class", at.plusSeconds(180))

        // When
        val result = list()

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val body = json(result)
        assertThat(texts(body)).containsExactly("without class", "active", "finished 2", "finished 1")
        assertThat(body["totalElements"].asInt()).isEqualTo(4)
    }

    @Test
    fun list_ofEntriesOfSeveralDays_respondsMostRecentFirst() {
        // Given
        insertEntry("october 3rd", Instant.parse("2026-10-03T09:00:00Z"))
        insertEntry("today 18:43", Instant.parse("2026-10-14T18:43:00Z"))
        insertEntry("yesterday", Instant.parse("2026-10-13T19:05:00Z"))
        insertEntry("today 18:20", Instant.parse("2026-10-14T18:20:00Z"))

        // When
        val body = json(list())

        // Then
        assertThat(texts(body)).containsExactly("today 18:43", "today 18:20", "yesterday", "october 3rd")
    }

    @Test
    fun list_ofEntriesWithTheSameDate_respondsByDescendingId() {
        // Given
        val at = Instant.parse("2026-10-14T10:00:00Z")
        repeat(4) { insertEntry("same $it", at) }

        // When
        val body = json(list())

        // Then
        val ids = body["items"].map { it["id"].asText() }
        assertThat(ids).isSortedAccordingTo(Comparator.reverseOrder())
    }

    @Test
    fun list_ofAPendingAndACompleteEntry_respondsEachWithItsTagsInNameOrder() {
        // Given
        val grammar = tagId("Gramática")
        val tenses = tagId("Tiempos verbales")
        register("pending")
        register("complete", ",\"explanation\": \"why\",\"tagIds\": [\"$tenses\",\"$grammar\"]")

        // When
        val items = json(list())["items"]

        // Then
        val pending = items.first { it["originalText"].asText() == "pending" }
        val complete = items.first { it["originalText"].asText() == "complete" }
        assertThat(pending["pending"].asBoolean()).isTrue()
        assertThat(complete["pending"].asBoolean()).isFalse()
        assertThat(complete["tags"].map { it["name"].asText() }).containsExactly("Gramática", "Tiempos verbales")
    }

    @Test
    fun list_ofRegisteredAndEditedEntries_respondsTheSameValuesAsTheirResponses() {
        // Given
        val registered = json(register("registered", ",\"explanation\": \"why\""))
        val toEdit = json(register("to edit"))
        val edited =
            json(
                this.client.patch(
                    "/api/entries/${toEdit["id"].asText()}",
                    this.session,
                    """{"correctedText": "fixed", "tagIds": ["${tagId("Gramática")}"]}""",
                ),
            )

        // When
        val items = json(list())["items"]

        // Then
        assertThat(items.first { it["id"] == registered["id"] }).isEqualTo(registered)
        assertThat(items.first { it["id"] == edited["id"] }).isEqualTo(edited)
    }

    @Test
    fun list_withoutEntries_respondsEmptyPage() {
        // When
        val body = json(list())

        // Then
        assertThat(body["items"]).isEmpty()
        assertThat(body["totalElements"].asInt()).isZero()
        assertThat(body["totalPages"].asInt()).isZero()
    }

    @Test
    fun list_of45Entries_respondsThreePagesWithoutRepetitions() {
        // Given
        val base = Instant.parse("2026-10-01T00:00:00Z")
        repeat(45) { insertEntry("entry $it", base.plusSeconds(it * 60L)) }

        // When
        val pages = (0..2).map { json(list("?page=$it&size=20")) }

        // Then
        assertThat(pages.map { it["items"].size() }).containsExactly(20, 20, 5)
        assertThat(pages.flatMap { texts(it) }).containsExactlyElementsOf((44 downTo 0).map { "entry $it" })
        assertThat(pages.map { it["totalElements"].asInt() }.toSet()).containsExactly(45)
        assertThat(pages.map { it["totalPages"].asInt() }.toSet()).containsExactly(3)
    }

    @Test
    fun list_of25EntriesWithoutParameters_respondsTheFirst20() {
        // Given
        val base = Instant.parse("2026-10-01T00:00:00Z")
        repeat(25) { insertEntry("entry $it", base.plusSeconds(it * 60L)) }

        // When
        val body = json(list())

        // Then
        assertThat(body["items"].size()).isEqualTo(20)
        assertThat(texts(body).first()).isEqualTo("entry 24")
        assertThat(body["page"].asInt()).isZero()
        assertThat(body["size"].asInt()).isEqualTo(20)
        assertThat(body["totalPages"].asInt()).isEqualTo(2)
    }

    @Test
    fun list_ofAPageBeyondTheLast_respondsEmptyItemsWithTheTotal() {
        // Given
        repeat(5) { insertEntry("entry $it", Instant.parse("2026-10-01T00:00:00Z").plusSeconds(it * 60L)) }

        // When
        val body = json(list("?page=3"))

        // Then
        assertThat(body["items"]).isEmpty()
        assertThat(body["totalElements"].asInt()).isEqualTo(5)
    }

    @Test
    fun list_withEntriesOfAnotherOwner_neitherShowsNorCountsThem() {
        // Given
        insertEntry("mine", Instant.parse("2026-10-14T10:00:00Z"))
        insertEntry("theirs", Instant.parse("2026-10-14T11:00:00Z"), ownerId = UUID.randomUUID().toString())

        // When
        val body = json(list())

        // Then
        assertThat(texts(body)).containsExactly("mine")
        assertThat(body["totalElements"].asInt()).isEqualTo(1)
    }

    @ParameterizedTest
    @CsvSource("size,0", "size,51", "size,abc", "page,-1", "page,abc")
    fun list_withAPageOrSizeOutOfRange_respondsBadRequest(
        parameter: String,
        value: String,
    ) {
        // When
        val result = list("?$parameter=$value")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
    }

    @Test
    fun list_withoutSession_respondsUnauthorized() {
        // When
        val result = list(session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
    }
}
