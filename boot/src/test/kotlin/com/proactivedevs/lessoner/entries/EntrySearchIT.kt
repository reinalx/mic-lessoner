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
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

@IntegrationTest
class EntrySearchIT {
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

    private fun search(
        q: String,
        extra: String = "",
        session: Cookie? = this.session,
    ) = this.client.get("/api/entries?q=$q$extra", session)

    private fun found(
        q: String,
        extra: String = "",
    ): List<String> {
        val page = json(search(q, extra))
        assertThat(page["totalElements"].asInt()).isEqualTo(page["items"].size())
        return page["items"].map { it["id"].asText() }
    }

    private fun highlightOf(
        q: String,
        id: String,
    ): JsonNode = json(search(q))["highlights"].first { it["entryId"].asText() == id }

    private fun ranges(node: JsonNode): List<Pair<Int, Int>> = node.map { it["start"].asInt() to it["end"].asInt() }

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun register(
        original: String,
        corrected: String = "Nothing to see",
        explanation: String? = null,
        tags: List<String> = emptyList(),
        classSession: String? = null,
        occurredAt: String = "2026-10-14T10:00:00Z",
    ): String {
        val body =
            buildString {
                append("""{"originalText": "$original", "correctedText": "$corrected"""")
                append(""", "tagIds": [${tags.joinToString { "\"$it\"" }}]""")
                explanation?.let { append(""", "explanation": "$it"""") }
                classSession?.let { append(""", "classSession": {"id": "$it"}""") }
                append("}")
            }
        val result =
            this.client.post(
                "/api/entries",
                this.session,
                body,
                headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )
        assertThat(result.response.status).isEqualTo(201)
        val id = json(result)["id"].asText()
        this.jdbcTemplate.update(
            "update lessoner.entry set occurred_at = ? where id = ?::uuid",
            Timestamp.from(Instant.parse(occurredAt)),
            id,
        )
        return id
    }

    private fun startClass(title: String): String {
        val result = this.client.post("/api/class-sessions", this.session, """{"title": "$title"}""")
        assertThat(result.response.status).isEqualTo(201)
        return json(result)["id"].asText()
    }

    private fun insertUntitledClass(): String {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            TestAuth.OWNER_ID,
            Timestamp.from(Instant.parse("2026-10-13T09:00:00Z")),
            Timestamp.from(Instant.parse("2026-10-13T10:00:00Z")),
        )
        return id.toString()
    }

    private fun insertEntryOfAnotherOwner(original: String) {
        val at = Timestamp.from(Instant.parse("2026-10-14T10:00:00Z"))
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint) values (?, ?, ?, 'corrected', ?, ?, ?, ?, ?)",
            UUID.randomUUID(),
            UUID.randomUUID(),
            original,
            at,
            at,
            at,
            UUID.randomUUID(),
            "a".repeat(64),
        )
    }

    @Test
    fun search_matchesTheTextsTheTagsAndTheClassTitle() {
        // Given
        val inOriginal = register("It is expected that the guys will come.")
        val inCorrected = register("The bridge was build.", "The bridge was built in 1990.")
        val inExplanation = register("I live here from 2010.", explanation = "Con since la accion sigue hasta hoy.")
        val inTag = register("I am agree", tags = listOf(tagId("Preposiciones")))

        // When / Then
        assertThat(found("expected")).containsExactly(inOriginal)
        assertThat(found("built")).containsExactly(inCorrected)
        assertThat(found("since")).containsExactly(inExplanation)
        assertThat(found("prepo")).containsExactly(inTag)
    }

    @Test
    fun search_byClassTitle_listsOnlyTheEntriesOfTheTitledClass() {
        // Given
        val untitled = insertUntitledClass()
        register("Three", classSession = untitled, occurredAt = "2026-10-13T09:30:00Z")
        register("Four")
        val sarah = startClass("Clase con Sarah")
        val first = register("One", classSession = sarah, occurredAt = "2026-10-15T10:00:00Z")
        val second = register("Two", classSession = sarah, occurredAt = "2026-10-16T10:00:00Z")

        // When / Then
        assertThat(found("sarah")).containsExactly(second, first)
    }

    @Test
    fun search_ignoresCaseAndAccents() {
        // Given
        val grammar = register("I have 30 years", tags = listOf(tagId("Gramática")))
        val natural = register("It sounds better", explanation = "Suena más natural con la pasiva")

        // When / Then
        assertThat(found("GRAMATICA")).containsExactly(grammar)
        assertThat(found("mas natural")).containsExactly(natural)
        assertThat(found("pasívá")).containsExactly(natural)
    }

    @Test
    fun search_toleratesModerateTyposOnly() {
        // Given
        val receive = register("I will recieve it tomorrow.", "I will receive it tomorrow.")
        val explained = register("She explain the problem to me.", "She explained the problem to me.")
        val expected = register("The guys are expect to come.", "The guys are expected to come.")
        register("The cat is black.")
        register("Use the phrasal form here.", explanation = "The verb is wrong.")

        // When / Then
        assertThat(found("recieve")).containsExactly(receive)
        assertThat(found("explaned")).containsExactly(explained)
        assertThat(found("exsplaind")).containsExactly(explained)
        assertThat(found("expectd")).containsExactly(expected)
        assertThat(found("expec")).containsExactly(expected)
        assertThat(found("expectd to come")).containsExactly(expected)
        assertThat(found("car")).isEmpty()
        assertThat(found("reseeve")).isEmpty()
        assertThat(found("phrasal verb")).isEmpty()
    }

    @Test
    fun search_matchingInSeveralPlaces_listsTheEntryOnce() {
        // Given
        val prepositions = startClass("Prepositions with Sarah")
        val entry = register("Prepo test", classSession = prepositions, tags = listOf(tagId("Preposiciones")))

        // When / Then
        assertThat(found("prepo")).containsExactly(entry)
    }

    @Test
    fun search_combinedWithPending_listsOnlyThePendingMatches() {
        // Given
        val grammar = tagId("Gramática")
        val pending = register("It is expected", occurredAt = "2026-10-10T10:00:00Z")
        register("It is expected", explanation = "x", tags = listOf(grammar), occurredAt = "2026-10-11T10:00:00Z")
        register("It is expected", explanation = "y", tags = listOf(grammar), occurredAt = "2026-10-12T10:00:00Z")

        // When / Then
        assertThat(found("expected", "&pending=true")).containsExactly(pending)
    }

    @Test
    fun search_keepsTheOrderByDateMixingExactAndTypoMatches() {
        // Given
        val oldest = register("I will receive it.", occurredAt = "2026-10-10T10:00:00Z")
        val middle = register("I recieve it.", occurredAt = "2026-10-11T10:00:00Z")
        val newest = register("I received it.", occurredAt = "2026-10-12T10:00:00Z")

        // When / Then
        assertThat(found("recieve")).containsExactly(newest, middle, oldest)
    }

    @Test
    fun search_withoutMatches_respondsAnEmptyPageWithEmptyHighlights() {
        // Given
        register("It is expected")
        insertEntryOfAnotherOwner("phrasal verb")

        // When
        val page = json(search("phrasal verb"))

        // Then
        assertThat(page["items"]).isEmpty()
        assertThat(page["totalElements"].asLong()).isZero()
        assertThat(page["highlights"].isArray).isTrue()
        assertThat(page["highlights"]).isEmpty()
    }

    @Test
    fun highlights_coverTheExactMatch() {
        // Given
        val id = register("It is expected that the guys will come.")

        // When
        val highlight = highlightOf("EXPECTED", id)

        // Then
        assertThat(ranges(highlight["originalText"])).containsExactly(6 to 14)
        assertThat(ranges(highlight["correctedText"])).isEmpty()
        assertThat(ranges(highlight["explanation"])).isEmpty()
        assertThat(highlight["tags"]).isEmpty()
    }

    @Test
    fun highlights_coverTheWholeWordWithATypoInEveryText() {
        // Given
        val explanation = "sujeto + be expected to"
        val id = register("The guys are expect to come.", "The guys are expected to come.", explanation)
        val start = explanation.indexOf("expected")

        // When
        val highlight = highlightOf("expectd", id)

        // Then
        assertThat(ranges(highlight["correctedText"])).containsExactly(13 to 21)
        assertThat(ranges(highlight["explanation"])).containsExactly(start to start + "expected".length)
    }

    @Test
    fun highlights_coverTheAccentedCharactersOfTheText() {
        // Given
        val id = register("It sounds better", explanation = "Suena más natural")

        // When / Then
        assertThat(ranges(highlightOf("mas", id)["explanation"])).containsExactly(6 to 9)
    }

    @Test
    fun highlights_includeOnlyTheMatchingTags() {
        // Given
        val prepositions = tagId("Preposiciones")
        val id = register("I am agree", tags = listOf(tagId("Gramática"), prepositions))

        // When
        val tags = highlightOf("prepo", id)["tags"]

        // Then
        assertThat(tags.map { it["tagId"].asText() }).containsExactly(prepositions)
        assertThat(ranges(tags[0]["ranges"])).containsExactly(0 to 5)
    }

    @Test
    fun highlights_ofAnEntryMatchingOnlyByItsClass_areEmpty() {
        // Given
        val id = register("I am agree", classSession = startClass("Clase con Sarah"))

        // When
        val highlight = highlightOf("sarah", id)

        // Then
        assertThat(highlight["originalText"]).isEmpty()
        assertThat(highlight["correctedText"]).isEmpty()
        assertThat(highlight["explanation"]).isEmpty()
        assertThat(highlight["tags"]).isEmpty()
    }

    @Test
    fun withoutSearch_respondsWithoutHighlights() {
        // Given
        register("It is expected")

        // When
        val page = json(this.client.get("/api/entries", this.session))

        // Then
        assertThat(page.has("highlights")).isFalse()
    }

    @ParameterizedTest
    @ValueSource(strings = ["a", "  a  "])
    fun tooShortSearch_respondsBadRequestOnQ(q: String) {
        // When
        val result = search(q)

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(result)["errors"].map { it["field"].asText() }).contains("q")
    }

    @Test
    fun tooLongSearch_respondsBadRequestOnQ() {
        // When
        val result = search("a".repeat(101))

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["errors"].map { it["field"].asText() }).contains("q")
    }

    @Test
    fun withoutSession_respondsUnauthorized() {
        // When
        val result = search("expected", session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
    }
}
