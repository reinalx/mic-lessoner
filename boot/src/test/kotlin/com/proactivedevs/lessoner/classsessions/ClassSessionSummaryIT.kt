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
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

@IntegrationTest
class ClassSessionSummaryIT {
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
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun summaryOf(
        id: Any,
        session: Cookie? = this.session,
    ) = this.client.get("/api/class-sessions/$id/summary", session)

    private fun finish(id: Any): MvcResult {
        val csrf = this.client.newCsrfCookie()
        val request =
            MockMvcRequestBuilders
                .request(HttpMethod.POST, "/api/class-sessions/$id/finish")
                .cookie(this.session, csrf)
                .header(AuthClient.CSRF_HEADER, csrf.value)
                .accept(MediaType.APPLICATION_JSON)
        return this.mockMvc.perform(request).andReturn()
    }

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun registerEntry(
        original: String,
        explanation: String?,
        vararg tags: String,
        type: String = "ERROR",
    ): String {
        val explanationPart = explanation?.let { ",\"explanation\": \"$it\"" } ?: ""
        val tagsPart = tags.joinToString(",") { "\"${tagId(it)}\"" }
        val result =
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "$original", "correctedText": "corrected", "type": "$type"$explanationPart, "tagIds": [$tagsPart]}""",
                headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )
        assertThat(result.response.status).isEqualTo(201)
        return json(result)["id"].asText()
    }

    private fun insertSession(
        ownerId: String = TestAuth.OWNER_ID,
        startedAt: Instant = Instant.now().minusSeconds(3600),
        endedAt: Instant? = null,
    ): UUID {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            ownerId,
            Timestamp.from(startedAt),
            endedAt?.let(Timestamp::from),
        )
        return id
    }

    private fun startClass(): String = json(this.client.post("/api/class-sessions", this.session, "{}"))["id"].asText()

    private fun topTags(body: JsonNode) = body["topTags"].map { it["tag"]["name"].asText() to it["count"].asInt() }

    @Test
    fun summary_ofTheFlowStartRegisterFinish_countsEverything() {
        // Given
        val id = startClass()
        registerEntry("one", "Because", "Gramática", "Vocabulario")
        registerEntry("two", "Because", "Gramática")
        registerEntry("three", "Because", "Gramática", "Preposiciones")
        registerEntry("four", "Because", "Preposiciones")
        registerEntry("five", "Because")
        registerEntry("six", null, "Vocabulario")
        finish(id)

        // When
        val result = summaryOf(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val body = json(result)
        assertThat(body["session"]["id"].asText()).isEqualTo(id)
        assertThat(body["session"]["endedAt"].isNull).isFalse()
        assertThat(body["durationMinutes"].asInt()).isZero()
        assertThat(body["entryCount"].asInt()).isEqualTo(6)
        assertThat(body["errorCount"].asInt()).isEqualTo(6)
        assertThat(body["improvementCount"].asInt()).isZero()
        assertThat(body["pendingCount"].asInt()).isEqualTo(2)
        assertThat(topTags(body)).containsExactly("Gramática" to 3, "Preposiciones" to 2, "Vocabulario" to 2)
        assertThat(body["topTags"][0]["tag"]["id"].asText()).isEqualTo(tagId("Gramática"))
        assertThat(body["topTags"][0]["tag"]["color"].asText()).isEqualTo("INDIGO")
    }

    @Test
    fun summary_ofAFinishedClass_measuresTheDurationInClockMinutes() {
        // Given
        val id =
            insertSession(
                startedAt = Instant.parse("2026-10-14T18:00:40Z"),
                endedAt = Instant.parse("2026-10-14T19:05:10Z"),
            )

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(body["durationMinutes"].asInt()).isEqualTo(65)
    }

    @Test
    fun summary_withTiedTags_ordersThemAlphabeticallyAndKeepsThree() {
        // Given
        val id = startClass()
        registerEntry("one", "Because", "Gramática", "Traducción literal")
        registerEntry("two", "Because", "Gramática", "Preposiciones")
        registerEntry("three", "Because", "Vocabulario")

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(topTags(body)).containsExactly("Gramática" to 2, "Preposiciones" to 1, "Traducción literal" to 1)
    }

    @Test
    fun summary_withFewerThanThreeTags_listsOnlyTheUsedOnes() {
        // Given
        val id = startClass()
        registerEntry("one", "Because", "Preposiciones")

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(topTags(body)).containsExactly("Preposiciones" to 1)
    }

    @Test
    fun summary_withEntriesWithoutTags_hasNoTopTags() {
        // Given
        val id = startClass()
        registerEntry("one", "Because")

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(body["topTags"]).isEmpty()
        assertThat(body["pendingCount"].asInt()).isEqualTo(1)
    }

    @Test
    fun summary_afterCompletingAPendingEntry_lowersThePendingCount() {
        // Given
        val id = startClass()
        val pending = registerEntry("one", null)
        registerEntry("two", "Because")
        assertThat(json(summaryOf(id))["pendingCount"].asInt()).isEqualTo(2)

        // When
        val edited =
            this.client.patch(
                "/api/entries/$pending",
                this.session,
                """{"explanation": "Because", "tagIds": ["${tagId("Gramática")}"]}""",
            )

        // Then
        assertThat(edited.response.status).isEqualTo(200)
        assertThat(json(summaryOf(id))["pendingCount"].asInt()).isEqualTo(1)
    }

    @Test
    fun summary_ofTheClassInProgress_hasNoDuration() {
        // Given
        val id = startClass()

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(body["session"]["endedAt"].isNull).isTrue()
        assertThat(body["durationMinutes"].isNull).isTrue()
    }

    @Test
    fun summary_ofAClassWithoutEntries_isAllZero() {
        // Given
        val id = insertSession(endedAt = Instant.now().minusSeconds(60))

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(listOf("entryCount", "errorCount", "improvementCount", "pendingCount").map { body[it].asInt() })
            .containsOnly(0)
        assertThat(body["topTags"]).isEmpty()
    }

    @Test
    fun summary_ignoresTheEntriesOfOtherClasses() {
        // Given
        val other = startClass()
        registerEntry("other", "Because", "Gramática")
        finish(other)
        val id = startClass()
        registerEntry("mine", null)

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(body["entryCount"].asInt()).isEqualTo(1)
        assertThat(body["topTags"]).isEmpty()
    }

    @Test
    fun summary_ofAClassOfAnotherOwner_respondsNotFound() {
        // Given
        val id = insertSession(ownerId = UUID.randomUUID().toString())

        // When
        val result = summaryOf(id)

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
    }

    @Test
    fun summary_ofAnUnknownClass_respondsNotFound() {
        // When
        val result = summaryOf(UUID.randomUUID())

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
    }

    @Test
    fun summary_withIdThatIsNotAUuid_respondsBadRequest() {
        // When
        val result = summaryOf("abc")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
    }

    @Test
    fun summary_withoutSession_respondsUnauthorized() {
        // When
        val result = summaryOf(UUID.randomUUID(), session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun summary_ofAClassWithErrorsAndImprovements_countsByTypeAndKeepsPendingOfBoth() {
        // Given
        val id = startClass()
        repeat(5) { registerEntry("error $it", "Because", "Gramática") }
        registerEntry("improvement", "Because", "Gramática", type = "IMPROVEMENT")
        registerEntry("pending improvement", null, type = "IMPROVEMENT")
        finish(id)

        // When
        val body = json(summaryOf(id))

        // Then
        assertThat(body["entryCount"].asInt()).isEqualTo(7)
        assertThat(body["errorCount"].asInt()).isEqualTo(5)
        assertThat(body["improvementCount"].asInt()).isEqualTo(2)
        assertThat(body["pendingCount"].asInt()).isEqualTo(1)
    }
}
