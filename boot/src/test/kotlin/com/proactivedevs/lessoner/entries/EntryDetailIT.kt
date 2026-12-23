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
class EntryDetailIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var client: AuthClient
    private lateinit var session: Cookie

    @BeforeEach
    fun logIn() {
        this.jdbcTemplate.update("delete from lessoner.entry_tag")
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun register(extra: String = ""): JsonNode =
        json(
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "I have 30 years", "correctedText": "I am 30 years old"$extra}""",
                headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            ),
        )

    private fun insertSession(
        title: String? = null,
        endedAt: Instant? = null,
    ): UUID {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, title, started_at, ended_at) values (?, ?::uuid, ?, ?, ?)",
            id,
            TestAuth.OWNER_ID,
            title,
            Timestamp.from(Instant.parse("2026-11-21T18:00:00Z")),
            endedAt?.let(Timestamp::from),
        )
        return id
    }

    private fun detail(
        id: String,
        session: Cookie? = this.session,
    ): MvcResult = this.client.get("/api/entries/$id", session)

    @Test
    fun get_withExplanationAndTags_returnsTheEntryWithTheTagsOrderedByName() {
        // Given
        val tags = ",\"tagIds\": [\"${tagId("Vocabulario")}\", \"${tagId("Gramática")}\"]"
        val created = register(",\"explanation\": \"Age goes with the verb to be\"$tags")

        // When
        val result = detail(created["id"].asText())

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val entry = json(result)["entry"]
        assertThat(entry["explanation"].asText()).isEqualTo("Age goes with the verb to be")
        assertThat(entry["pending"].asBoolean()).isFalse()
        assertThat(entry["tags"].map { it["name"].asText() }).containsExactly("Gramática", "Vocabulario")
    }

    @Test
    fun get_afterAnEdit_returnsTheSameEntryAsTheEditResponse() {
        // Given
        val created = register()
        val id = created["id"].asText()
        val edited =
            json(
                this.client.patch(
                    "/api/entries/$id",
                    this.session,
                    """{"correctedText": "I'm 30 years old", "explanation": "Contraction"}""",
                ),
            )

        // When
        val result = detail(id)

        // Then
        assertThat(json(result)["entry"]).isEqualTo(edited)
    }

    @Test
    fun get_withoutExplanationOrTags_returnsAPendingEntry() {
        // Given
        val created = register()

        // When
        val entry = json(detail(created["id"].asText()))["entry"]

        // Then
        assertThat(entry["pending"].asBoolean()).isTrue()
        assertThat(entry["explanation"].isNull).isTrue()
        assertThat(entry["tags"]).isEmpty()
    }

    @Test
    fun get_withLongExplanation_returnsItWhole() {
        // Given
        val explanation = "x".repeat(2000)
        val created = register(",\"explanation\": \"$explanation\"")

        // When
        val entry = json(detail(created["id"].asText()))["entry"]

        // Then
        assertThat(entry["explanation"].asText()).hasSize(2000)
    }

    @Test
    fun get_withEntryOfAFinishedUntitledClass_returnsTheClassWithItsDates() {
        // Given
        val endedAt = Instant.parse("2026-11-21T19:00:00Z")
        val classId = insertSession(endedAt = endedAt)
        val created = register(",\"classSession\": {\"id\": \"$classId\"}")

        // When
        val detail = json(detail(created["id"].asText()))

        // Then
        val classSession = detail["classSession"]
        assertThat(classSession["id"].asText()).isEqualTo(classId.toString())
        assertThat(classSession["title"].isNull).isTrue()
        assertThat(Instant.parse(classSession["startedAt"].asText())).isEqualTo(Instant.parse("2026-11-21T18:00:00Z"))
        assertThat(Instant.parse(classSession["endedAt"].asText())).isEqualTo(endedAt)
        assertThat(detail["entry"]["classSessionId"].asText()).isEqualTo(classId.toString())
    }

    @Test
    fun get_withEntryOfTheClassInProgress_returnsTheClassWithoutEndDate() {
        // Given
        val classId = insertSession(title = "Phrasal verbs")
        val created = register()

        // When
        val classSession = json(detail(created["id"].asText()))["classSession"]

        // Then
        assertThat(classSession["id"].asText()).isEqualTo(classId.toString())
        assertThat(classSession["title"].asText()).isEqualTo("Phrasal verbs")
        assertThat(classSession["endedAt"].isNull).isTrue()
    }

    @Test
    fun get_withEntryWithoutClass_returnsNullClassSession() {
        // Given
        val created = register()

        // When
        val detail = json(detail(created["id"].asText()))

        // Then
        assertThat(detail["entry"]["classSessionId"].isNull).isTrue()
        assertThat(detail["classSession"].isNull).isTrue()
    }

    @Test
    fun get_afterRenamingTheClass_returnsTheNewTitle() {
        // Given
        val classId = insertSession(endedAt = Instant.parse("2026-11-21T19:00:00Z"))
        val created = register(",\"classSession\": {\"id\": \"$classId\"}")
        this.client.patch("/api/class-sessions/$classId", this.session, """{"title": "Conditionals"}""")

        // When
        val classSession = json(detail(created["id"].asText()))["classSession"]

        // Then
        assertThat(classSession["title"].asText()).isEqualTo("Conditionals")
    }

    @Test
    fun get_withEntryOfAnotherOwner_respondsNotFoundLikeAnUnknownOne() {
        // Given
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint) values (?, ?, 'x', 'y', now(), now(), now(), ?, ?)",
            id,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "0".repeat(64),
        )

        // When
        val other = detail(id.toString())
        val unknown = detail(UUID.randomUUID().toString())

        // Then
        assertThat(other.response.status).isEqualTo(404)
        assertThat(json(other)["code"].asText()).isEqualTo("ENTRY_NOT_FOUND")
        assertThat(unknown.response.status).isEqualTo(404)
        assertThat(json(unknown)["code"].asText()).isEqualTo("ENTRY_NOT_FOUND")
        assertThat(other.response.contentAsString).doesNotContain("originalText")
    }

    @Test
    fun get_withIdThatIsNotAUuid_respondsBadRequestOnId() {
        // When
        val result = detail("abc")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(result)["errors"].map { it["field"].asText() }).contains("id")
    }

    @Test
    fun get_withoutSession_respondsUnauthorized() {
        // When
        val result = detail(UUID.randomUUID().toString(), session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    private fun reviewed(id: String) {
        this.jdbcTemplate.update(
            "insert into lessoner.review_item " +
                "(entry_id, owner_id, level, mastered, reviewed_at, due_at, lapses, hits) " +
                "values (?::uuid, ?::uuid, 1, false, '2026-12-01T10:00:00Z', '2026-12-02T10:00:00Z', 5, 4)",
            id,
            TestAuth.OWNER_ID,
        )
    }

    private fun review(id: String) = json(detail(id))["review"]

    @Test
    fun get_aReviewedEntry_returnsItsReviewState() {
        val id = register()["id"].asText()
        reviewed(id)

        val review = review(id)

        assertThat(review["level"].asInt()).isEqualTo(1)
        assertThat(review["mastered"].asBoolean()).isFalse()
        assertThat(review["dueAt"].asText()).isEqualTo("2026-12-02T10:00:00Z")
        assertThat(review["masteredAt"].isNull).isTrue()
        assertThat(review["correctAnswers"].asInt()).isEqualTo(4)
        assertThat(review["wrongAnswers"].asInt()).isEqualTo(5)
    }

    @Test
    fun get_aNewEntry_returnsANullReview() {
        val id = register()["id"].asText()

        assertThat(review(id).isNull).isTrue()
    }

    @Test
    fun get_afterEditingASentence_returnsANullReview() {
        val id = register()["id"].asText()
        reviewed(id)

        this.client.patch("/api/entries/$id", this.session, """{"originalText": "I has 30 years"}""")

        assertThat(review(id).isNull).isTrue()
    }

    @Test
    fun get_afterEditingOnlyTheExplanation_keepsTheReview() {
        val id = register()["id"].asText()
        reviewed(id)

        this.client.patch("/api/entries/$id", this.session, """{"explanation": "Age goes with to be"}""")

        assertThat(review(id)["wrongAnswers"].asInt()).isEqualTo(5)
    }
}
