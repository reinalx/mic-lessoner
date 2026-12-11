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
class EntryFiltersIT {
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

    private fun texts(query: String) = json(list(query))["items"].map { it["originalText"].asText() }

    private fun total(query: String) = json(list(query))["totalElements"].asLong()

    private fun tagId(name: String): String =
        json(this.client.get("/api/tags", this.session)).first { it["name"].asText() == name }["id"].asText()

    private fun register(
        original: String,
        occurredAt: String = "2026-10-14T10:00:00Z",
        tags: List<String> = emptyList(),
        type: String = "ERROR",
        explanation: String? = null,
        classSession: UUID? = null,
    ): String {
        val body =
            buildString {
                append("""{"originalText": "$original", "correctedText": "corrected", "type": "$type"""")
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

    private fun registerAroundOctoberInMadrid() {
        register("30 Sep 23:30", "2026-09-30T21:30:00Z")
        register("1 Oct 00:10", "2026-09-30T22:10:00Z")
        register("31 Oct 23:50", "2026-10-31T22:50:00Z")
        register("1 Nov 00:05", "2026-10-31T23:05:00Z")
    }

    @Test
    fun period_closed_listsOnlyTheEntriesOfThoseDaysInTheTimeZone() {
        // Given
        registerAroundOctoberInMadrid()
        val query = "?occurredFrom=2026-10-01&occurredTo=2026-10-31&timeZone=Europe/Madrid"

        // When / Then
        assertThat(texts(query)).containsExactly("31 Oct 23:50", "1 Oct 00:10")
        assertThat(total(query)).isEqualTo(2)
    }

    @Test
    fun period_ofASingleDayOrOpen_listsTheEntriesOnThatSide() {
        // Given
        registerAroundOctoberInMadrid()
        register("13 Oct", "2026-10-13T08:00:00Z")

        // When / Then
        assertThat(texts("?occurredFrom=2026-10-13&occurredTo=2026-10-13&timeZone=Europe/Madrid"))
            .containsExactly("13 Oct")
        assertThat(texts("?occurredFrom=2026-10-01&timeZone=Europe/Madrid"))
            .containsExactly("1 Nov 00:05", "31 Oct 23:50", "13 Oct", "1 Oct 00:10")
        assertThat(texts("?occurredTo=2026-10-31&timeZone=Europe/Madrid"))
            .containsExactly("31 Oct 23:50", "13 Oct", "1 Oct 00:10", "30 Sep 23:30")
    }

    @Test
    fun type_improvement_listsOnlyTheImprovements() {
        // Given
        repeat(3) { register("error $it") }
        repeat(2) { register("improvement $it", type = "IMPROVEMENT") }

        // When / Then
        assertThat(texts("?type=IMPROVEMENT")).containsExactlyInAnyOrder("improvement 0", "improvement 1")
        assertThat(total("?type=IMPROVEMENT")).isEqualTo(2)
        assertThat(total("")).isEqualTo(5)
    }

    @Test
    fun tags_listsTheEntriesWithAnyOfThemOnce() {
        // Given
        val grammar = tagId("Gramática")
        val tenses = tagId("Tiempos verbales")
        register("grammar", "2026-10-10T10:00:00Z", listOf(grammar))
        register("tenses", "2026-10-11T10:00:00Z", listOf(tenses))
        register("both", "2026-10-12T10:00:00Z", listOf(grammar, tenses))
        register("prepositions", "2026-10-13T10:00:00Z", listOf(tagId("Preposiciones")))
        val query = "?tagId=$grammar&tagId=$tenses"

        // When / Then
        assertThat(texts(query)).containsExactly("both", "tenses", "grammar")
        assertThat(total(query)).isEqualTo(3)
        assertThat(texts("?tagId=${UUID.randomUUID()}")).isEmpty()
    }

    @Test
    fun untagged_listsTheEntriesWithoutTagsAloneOrAlongsideTheTagsAskedFor() {
        // Given
        val grammar = tagId("Gramática")
        register("untagged one", "2026-10-10T10:00:00Z")
        register("untagged two", "2026-10-11T10:00:00Z", type = "IMPROVEMENT")
        register("grammar", "2026-10-12T10:00:00Z", listOf(grammar))
        register("prepositions", "2026-10-13T10:00:00Z", listOf(tagId("Preposiciones")))

        // When / Then
        assertThat(texts("?untagged=true")).containsExactly("untagged two", "untagged one")
        assertThat(total("?untagged=true")).isEqualTo(2)
        assertThat(texts("?tagId=$grammar&untagged=true"))
            .containsExactly("grammar", "untagged two", "untagged one")
        assertThat(total("?tagId=$grammar&untagged=true")).isEqualTo(3)
        assertThat(texts("?untagged=false")).hasSize(4)
    }

    @Test
    fun untagged_combinesWithThePeriodAndTheType() {
        // Given
        register("september", "2026-09-30T21:59:59Z")
        register("october", "2026-09-30T22:00:00Z")
        register("improvement", "2026-10-05T10:00:00Z", type = "IMPROVEMENT")
        register("tagged", "2026-10-06T10:00:00Z", listOf(tagId("Gramática")))
        val query =
            "?untagged=true&type=ERROR&occurredFrom=2026-10-01&occurredTo=2026-10-10&timeZone=Europe/Madrid"

        // When / Then
        assertThat(texts(query)).containsExactly("october")
    }

    @Test
    fun untagged_leavesOutTheEntriesWhoseTagsAreAllDeleted() {
        // Given
        val name = "Temporal ${UUID.randomUUID()}".take(30)
        val deleted = json(this.client.post("/api/tags", this.session, """{"name": "$name"}"""))["id"].asText()
        register("only deleted tag", tags = listOf(deleted))
        this.client.delete("/api/tags/$deleted", this.session)

        // When / Then
        assertThat(texts("?untagged=true")).isEmpty()
        assertThat(texts("")).containsExactly("only deleted tag")
    }

    @Test
    fun untaggedThatIsNotABoolean_respondsBadRequestOnIt() {
        // When
        val result = list("?untagged=quizas")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val problem = json(result)
        assertThat(problem["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(problem["errors"].map { it["field"].asText() }).contains("untagged")
    }

    @Test
    fun classSession_listsTheEntriesOfThatClassOrWithoutClass() {
        // Given
        val finished = insertSession(Instant.parse("2026-10-14T11:00:00Z"))
        register("in finished", classSession = finished)
        register("without class")
        insertSession(null)
        register("in active")

        // When / Then
        assertThat(texts("?classSession=$finished")).containsExactly("in finished")
        assertThat(texts("?classSession=none")).containsExactly("without class")
        assertThat(texts("?classSession=${UUID.randomUUID()}")).isEmpty()
        assertThat(texts("")).hasSize(3)
    }

    @Test
    fun everyFilterTogether_listsOnlyTheEntriesThatMatchAllOfThemMostRecentFirst() {
        // Given
        val grammar = tagId("Gramática")
        register("older match", "2026-10-02T10:00:00Z", listOf(grammar))
        register("newer match", "2026-10-20T10:00:00Z", listOf(grammar))
        register("complete", "2026-10-05T10:00:00Z", listOf(grammar), explanation = "why")
        register("improvement", "2026-10-06T10:00:00Z", listOf(grammar), type = "IMPROVEMENT")
        register("untagged", "2026-10-07T10:00:00Z")
        register("september", "2026-09-20T10:00:00Z", listOf(grammar))
        val deleted = register("deleted", "2026-10-08T10:00:00Z", listOf(grammar))
        this.client.delete("/api/entries/$deleted", this.session)
        insertEntryOfAnotherOwner("of another owner")
        val query = "?type=ERROR&tagId=$grammar&pending=true&occurredFrom=2026-10-01&timeZone=Europe/Madrid"

        // When / Then
        assertThat(texts(query)).containsExactly("newer match", "older match")
        assertThat(total(query)).isEqualTo(2)
    }

    @Test
    fun filteredPages_bringEveryEntryOnceWithTheirTotals() {
        // Given
        val base = Instant.parse("2026-10-01T10:00:00Z")
        repeat(45) { register("match $it", base.plusSeconds(it * 60L).toString(), type = "IMPROVEMENT") }
        register("error")
        val query = "?type=IMPROVEMENT&size=20"

        // When
        val pages = (0..2).map { json(list("$query&page=$it")) }

        // Then
        assertThat(
            pages.flatMap { page ->
                page["items"].map { it["id"].asText() }
            },
        ).doesNotHaveDuplicates().hasSize(45)
        assertThat(pages.map { it["totalElements"].asLong() }).containsOnly(45L)
        assertThat(pages.map { it["totalPages"].asInt() }).containsOnly(3)
    }

    @Test
    fun noMatches_respondsAnEmptyPage() {
        // Given
        register("error")

        // When
        val page = json(list("?type=IMPROVEMENT"))

        // Then
        assertThat(page["items"]).isEmpty()
        assertThat(page["totalElements"].asLong()).isZero()
        assertThat(page["totalPages"].asInt()).isZero()
    }

    @Test
    fun withoutFilters_listsEveryEntryOfTheOwner() {
        // Given
        register("error", "2026-10-10T10:00:00Z")
        register("improvement", "2026-10-11T10:00:00Z", type = "IMPROVEMENT")
        insertEntryOfAnotherOwner("of another owner")

        // When / Then
        assertThat(texts("")).containsExactly("improvement", "error")
        assertThat(total("")).isEqualTo(2)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "occurredFrom=2026-10-31&occurredTo=2026-10-01&timeZone=Europe/Madrid|occurredTo",
            "occurredFrom=2026-10-01|timeZone",
            "occurredFrom=2026-10-01&timeZone=Marte/Olympus|timeZone",
            "occurredFrom=2026-13-45&timeZone=Europe/Madrid|occurredFrom",
            "type=TYPO|type",
            "classSession=ayer|classSession",
        ],
    )
    fun invalidFilter_respondsBadRequestOnThatParameter(case: String) {
        // Given
        val (query, field) = case.split("|")

        // When
        val result = list("?$query")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val problem = json(result)
        assertThat(problem["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(problem["errors"].map { it["field"].asText() }).contains(field)
    }

    @Test
    fun moreThan50Tags_respondsBadRequest() {
        // Given
        val tags = (1..51).joinToString("&") { "tagId=${UUID.randomUUID()}" }

        // When
        val result = list("?$tags")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
    }

    @Test
    fun withoutSession_respondsUnauthorized() {
        // When
        val result = list("?type=ERROR", session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
    }
}
