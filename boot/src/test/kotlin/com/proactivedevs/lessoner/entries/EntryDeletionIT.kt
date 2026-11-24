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
class EntryDeletionIT {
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

    private fun delete(
        id: String,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ) = this.client.delete("/api/entries/$id", session, csrf)

    private fun restore(
        id: String,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ) = this.client.post("/api/entries/$id/restore", session, "", csrf = csrf)

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun tagNames(): List<String> = json(this.client.get("/api/tags", this.session)).map { it["name"].asText() }

    private fun finishedSession(): String {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            TestAuth.OWNER_ID,
            Timestamp.from(Instant.now().minusSeconds(7200)),
            Timestamp.from(Instant.now().minusSeconds(3600)),
        )
        return id.toString()
    }

    private fun register(
        original: String = "I have 30 years",
        explanation: String? = "Age goes with to be",
        classSessionId: String? = null,
        vararg tags: String,
    ): JsonNode {
        val explanationPart = explanation?.let { ",\"explanation\": \"$it\"" } ?: ""
        val classPart = classSessionId?.let { ",\"classSession\": {\"id\": \"$it\"}" } ?: ""
        val tagsPart = tags.joinToString(",") { "\"${tagId(it)}\"" }
        val result =
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "$original", "correctedText": "corrected"$explanationPart$classPart, "tagIds": [$tagsPart]}""",
                headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )
        assertThat(result.response.status).isEqualTo(201)
        return json(result)
    }

    private fun insertDeletedEntryOfOtherOwner(): String {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint, deleted_at) " +
                "values (?, ?, 'x', 'y', now(), now(), now(), ?, ?, now())",
            id,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "0".repeat(64),
        )
        return id.toString()
    }

    private fun isDeleted(id: String): Boolean? =
        this.jdbcTemplate
            .queryForList("select deleted_at from lessoner.entry where id = ?::uuid", id)
            .singleOrNull()
            ?.let { it["deleted_at"] != null }

    private fun entriesOf(classSessionId: String): JsonNode =
        json(this.client.get("/api/class-sessions/$classSessionId/entries", this.session))

    private fun entryIdsOf(classSessionId: String): List<String> =
        entriesOf(classSessionId)["entries"].map { it["id"].asText() }

    private fun summaryOf(classSessionId: String): JsonNode =
        json(this.client.get("/api/class-sessions/$classSessionId/summary", this.session))

    private fun classList(): JsonNode =
        json(this.client.get("/api/class-sessions?timeZone=Europe/Madrid", this.session))

    private fun assertNotFound(result: MvcResult) {
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("ENTRY_NOT_FOUND")
    }

    @Test
    fun delete_ownEntry_respondsNoContentAndHidesItFromItsClass() {
        // Given
        val classSessionId = finishedSession()
        val kept = register(classSessionId = classSessionId)["id"].asText()
        val deleted = register(classSessionId = classSessionId)["id"].asText()

        // When
        val result = delete(deleted)

        // Then
        assertThat(result.response.status).isEqualTo(204)
        assertThat(result.response.contentAsString).isEmpty()
        assertThat(entryIdsOf(classSessionId)).containsExactly(kept)
    }

    @Test
    fun delete_twice_respondsNoContentAgain() {
        // Given
        val id = register()["id"].asText()
        delete(id)

        // When / Then
        assertThat(delete(id).response.status).isEqualTo(204)
    }

    @Test
    fun delete_entryOfOtherOwner_respondsNotFoundAndKeepsIt() {
        // Given
        val id = UUID.randomUUID().toString()
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint) values (?::uuid, ?, 'x', 'y', now(), now(), now(), ?, ?)",
            id,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "0".repeat(64),
        )

        // When / Then
        assertNotFound(delete(id))
        assertThat(isDeleted(id)).isFalse()
    }

    @Test
    fun delete_missingEntryOrInvalidId_respondsNotFoundOrBadRequest() {
        assertNotFound(delete(UUID.randomUUID().toString()))

        val invalid = delete("abc")
        assertThat(invalid.response.status).isEqualTo(400)
        assertThat(json(invalid)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(invalid)["errors"].map { it["field"].asText() }).contains("id")
    }

    @Test
    fun delete_withoutSessionOrCsrf_respondsUnauthorizedOrForbiddenAndKeepsIt() {
        // Given
        val id = register()["id"].asText()

        // When / Then
        assertThat(delete(id, session = null).response.status).isEqualTo(401)
        assertThat(delete(id, csrf = null).response.status).isEqualTo(403)
        assertThat(isDeleted(id)).isFalse()
    }

    @Test
    fun restore_deletedEntry_respondsOkWithItIntactAndBackInItsPlace() {
        // Given
        val classSessionId = finishedSession()
        register(original = "first", classSessionId = classSessionId)
        val entry = register(classSessionId = classSessionId, tags = arrayOf("Gramática", "Tiempos verbales"))
        register(original = "last", classSessionId = classSessionId)
        val id = entry["id"].asText()
        val entriesBefore = entriesOf(classSessionId)
        delete(id)

        // When
        val result = restore(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)).isEqualTo(entry)
        assertThat(entriesOf(classSessionId)).isEqualTo(entriesBefore)
    }

    @Test
    fun restore_twice_respondsOkWithTheSameEntry() {
        // Given
        val entry = register()
        val id = entry["id"].asText()
        delete(id)
        restore(id)

        // When
        val result = restore(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)).isEqualTo(entry)
    }

    @Test
    fun restore_deletedEntryOfOtherOwner_respondsNotFoundAndKeepsItDeleted() {
        // Given
        val id = insertDeletedEntryOfOtherOwner()

        // When / Then
        assertNotFound(restore(id))
        assertThat(isDeleted(id)).isTrue()
    }

    @Test
    fun restore_invalidIdOrWithoutSessionOrCsrf_respondsBadRequestUnauthorizedOrForbidden() {
        // Given
        val id = register()["id"].asText()
        delete(id)

        // When / Then
        assertThat(restore("abc").response.status).isEqualTo(400)
        assertThat(restore(id, session = null).response.status).isEqualTo(401)
        assertThat(restore(id, csrf = null).response.status).isEqualTo(403)
        assertThat(isDeleted(id)).isTrue()
    }

    @Test
    fun delete_anotherEntry_deletesThePreviousOneForGood() {
        // Given
        val first = register()["id"].asText()
        val second = register()["id"].asText()
        delete(first)

        // When
        delete(second)

        // Then
        assertNotFound(restore(first))
        assertNotFound(delete(first))
        assertThat(isDeleted(first)).isNull()
        assertThat(restore(second).response.status).isEqualTo(200)
    }

    @Test
    fun delete_ownEntry_doesNotPurgeTheDeletedEntryOfOtherOwner() {
        // Given
        val stranger = insertDeletedEntryOfOtherOwner()

        // When
        delete(register()["id"].asText())

        // Then
        assertThat(isDeleted(stranger)).isTrue()
    }

    @Test
    fun delete_pendingEntryOfAClass_removesItFromItsEntriesAndSummary() {
        // Given
        val classSessionId = finishedSession()
        register(classSessionId = classSessionId, tags = arrayOf("Gramática"))
        register(classSessionId = classSessionId, tags = arrayOf("Gramática"))
        val pending = register(explanation = null, classSessionId = classSessionId)["id"].asText()
        assertThat(summaryOf(classSessionId)["pendingCount"].asInt()).isOne()

        // When
        delete(pending)

        // Then
        assertThat(entryIdsOf(classSessionId)).hasSize(2)
        val summary = summaryOf(classSessionId)
        assertThat(summary["entryCount"].asInt()).isEqualTo(2)
        assertThat(summary["pendingCount"].asInt()).isZero()
    }

    @Test
    fun delete_entryOfAFinishedClass_countsOneLessInTheClassList() {
        // Given
        val classSessionId = finishedSession()
        register(classSessionId = classSessionId)
        val id = register(classSessionId = classSessionId)["id"].asText()
        val before = classList()

        // When
        delete(id)

        // Then
        val item = classList()["items"].single { it["session"]["id"].asText() == classSessionId }
        assertThat(item["entryCount"].asInt()).isEqualTo(1)
        restore(id)
        assertThat(classList()).isEqualTo(before)
    }

    @Test
    fun delete_onlyEntryWithATag_ordersItAsAnUnusedTag() {
        // Given
        val namesWithoutUses = tagNames()
        val id = register(tags = arrayOf("Phrasal verbs"))["id"].asText()
        assertThat(tagNames().first()).isEqualTo("Phrasal verbs")

        // When
        delete(id)

        // Then
        assertThat(tagNames()).isEqualTo(namesWithoutUses)
        restore(id)
        assertThat(tagNames().first()).isEqualTo("Phrasal verbs")
    }

    @Test
    fun edit_deletedEntry_respondsNotFound() {
        // Given
        val id = register()["id"].asText()
        delete(id)

        // When / Then
        assertNotFound(this.client.patch("/api/entries/$id", this.session, """{"explanation": "Because"}"""))
    }

    @Test
    fun get_deletedEntry_respondsNotFound() {
        // Given
        val id = register()["id"].asText()
        delete(id)

        // When / Then
        assertNotFound(this.client.get("/api/entries/$id", this.session))
    }
}
