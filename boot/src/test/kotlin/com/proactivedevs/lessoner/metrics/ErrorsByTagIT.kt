package com.proactivedevs.lessoner.metrics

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
import com.proactivedevs.lessoner.domain.tag.TagId
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

@IntegrationTest
class ErrorsByTagIT {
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
    private val december = Instant.parse("2026-12-03T17:00:00Z")
    private val november = Instant.parse("2026-11-03T17:00:00Z")

    private val firstTenDays =
        "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-10&timeZone=Europe/Madrid"

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun json(content: String): JsonNode = this.objectMapper.readTree(content)

    private fun tagId(name: String): TagId =
        json(
            this.client
                .get("/api/tags", this.session)
                .response.contentAsString,
        ).first { it["name"].asText() == name }
            .let { TagId(UUID.fromString(it["id"].asText())) }

    private fun createTag(): Pair<TagId, String> {
        val name = "Temporal ${UUID.randomUUID()}".take(30)
        val result = this.client.post("/api/tags", this.session, """{"name": "$name"}""")
        assertThat(result.response.status).isEqualTo(201)
        return TagId(UUID.fromString(json(result.response.contentAsString)["id"].asText())) to name
    }

    private fun register(
        occurredAt: Instant,
        vararg tags: TagId,
        times: Int = 1,
        type: EntryType = EntryType.ERROR,
        ownerId: OwnerId = this.owner,
    ) = repeat(times) {
        val entry =
            Entry.register(
                ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                tags.toSet(),
                null,
                occurredAt,
                type = type,
            )
        this.transactionTemplate.executeWithoutResult {
            this.entryRepository.insertIfAbsent(
                entry,
                IdempotencyKey(UUID.randomUUID()),
                RequestFingerprint.of(entry.id.value.toString()),
            )
        }
    }

    private fun errorsByTag(
        query: String,
        session: Cookie? = this.session,
    ) = this.client.get("/api/metrics/errors-by-tag?$query", session)

    private fun body(query: String = this.firstTenDays): JsonNode {
        val result = errorsByTag(query)
        assertThat(result.response.status).isEqualTo(200)
        return json(result.response.contentAsString)
    }

    private fun name(row: JsonNode): String? = row["tag"].takeUnless { it.isNull }?.get("name")?.asText()

    private fun rows(list: JsonNode) =
        list.map { row ->
            listOf(name(row), row["errors"].asInt(), row["previousErrors"].asText(), row["trend"].asText())
        }

    @Test
    fun givenAMonthInProgress_whenErrorsByTag_thenRanksJudgesAndHighlightsTheTags() {
        // Given
        val tenses = tagId("Tiempos verbales")
        val grammar = tagId("Gramática")
        val prepositions = tagId("Preposiciones")
        val vocabulary = tagId("Vocabulario")
        val articles = tagId("Artículos")
        val wordOrder = tagId("Orden de palabras")
        val collocations = tagId("Collocations")
        register(this.december, times = 6)
        register(this.november, times = 5)
        register(this.december, tenses, times = 5)
        register(this.november, tenses, times = 4)
        register(this.december, grammar, times = 3)
        register(this.november, grammar, times = 3)
        register(this.december, prepositions, times = 3)
        register(this.november, prepositions, times = 9)
        register(this.december, articles, times = 2)
        register(this.december, vocabulary, times = 2)
        register(this.november, vocabulary, times = 4)
        register(this.december, wordOrder)
        register(this.november, wordOrder, times = 2)
        register(this.november, collocations, times = 3)

        // When
        val body = body()

        // Then
        assertThat(body["period"]["days"].asInt()).isEqualTo(10)
        assertThat(body["comparisonPeriod"]["from"].asText()).isEqualTo("2026-11-01")
        assertThat(body["errors"].asInt()).isEqualTo(22)
        assertThat(body["previousErrors"].asInt()).isEqualTo(30)
        assertThat(rows(body["tags"])).containsExactly(
            listOf(null, 6, "5", "UP"),
            listOf("Tiempos verbales", 5, "4", "UP"),
            listOf("Gramática", 3, "3", "SAME"),
            listOf("Preposiciones", 3, "9", "DOWN"),
            listOf("Artículos", 2, "0", "NEW"),
            listOf("Vocabulario", 2, "4", "DOWN"),
            listOf("Orden de palabras", 1, "2", "DOWN"),
            listOf("Collocations", 0, "3", "DOWN"),
        )
        assertThat(body["mostErrors"].map(::name)).containsExactly("Tiempos verbales", "Gramática", "Preposiciones")
        assertThat(body["mostImproved"].map(::name))
            .containsExactly("Preposiciones", "Collocations", "Vocabulario")
    }

    @Test
    fun givenAnErrorWithSeveralTags_whenErrorsByTag_thenCountsInEachOneButOnceInTheTotalLikeTheSummary() {
        // Given
        val grammar = tagId("Gramática")
        val tenses = tagId("Tiempos verbales")
        register(this.december, grammar, tenses)
        register(this.december, grammar)
        register(this.december, tagId("Preposiciones"), type = EntryType.IMPROVEMENT)

        // When
        val body = body()
        val summary =
            json(
                this.client
                    .get("/api/metrics/summary?$firstTenDays", this.session)
                    .response.contentAsString,
            )

        // Then
        assertThat(body["tags"].map { name(it) to it["errors"].asInt() })
            .containsExactly("Gramática" to 2, "Tiempos verbales" to 1)
        assertThat(body["errors"].asInt()).isEqualTo(2).isEqualTo(summary["current"]["errors"].asInt())
    }

    @Test
    fun givenADeletedTag_whenErrorsByTag_thenItsErrorsOnlyCountInTheTotal() {
        // Given
        val (deleted, _) = createTag()
        register(this.december, deleted, times = 3)
        assertThat(
            this.client
                .delete("/api/tags/${deleted.value}", this.session)
                .response.status,
        ).isEqualTo(204)

        // When
        val body = body()

        // Then
        assertThat(body["errors"].asInt()).isEqualTo(3)
        assertThat(body["tags"]).isEmpty()
    }

    @Test
    fun givenAnEmptyComparisonPeriod_whenErrorsByTag_thenHasNoVerdicts() {
        // Given
        register(this.december, tagId("Gramática"), times = 2)

        // When
        val body = body()

        // Then
        assertThat(body["previousErrors"].isNull).isTrue()
        assertThat(body["tags"].single()["previousErrors"].isNull).isTrue()
        assertThat(body["tags"].single()["trend"].isNull).isTrue()
        assertThat(body["mostImproved"]).isEmpty()
    }

    @Test
    fun givenAComparisonWithOnlyImprovements_whenErrorsByTag_thenTheTagsAreNew() {
        // Given
        register(this.december, tagId("Gramática"))
        register(this.november, type = EntryType.IMPROVEMENT)

        // When
        val body = body()

        // Then
        assertThat(body["previousErrors"].asInt()).isZero()
        assertThat(body["tags"].single()["trend"].asText()).isEqualTo("NEW")
    }

    @Test
    fun givenAPeriodWithoutErrors_whenErrorsByTag_thenShowsWhatIsNoLongerFailed() {
        // Given
        register(this.november, tagId("Preposiciones"), times = 6)

        // When
        val body = body()

        // Then
        assertThat(body["errors"].asInt()).isZero()
        assertThat(body["previousErrors"].asInt()).isEqualTo(6)
        assertThat(body["mostErrors"]).isEmpty()
        assertThat(rows(body["tags"])).containsExactly(listOf("Preposiciones", 0, "6", "DOWN"))
        assertThat(body["mostImproved"].map(::name)).containsExactly("Preposiciones")
    }

    @Test
    fun givenEntriesAroundTheDayBounds_whenErrorsByTag_thenUsesTheDaysOfTheTimeZone() {
        // Given
        register(Instant.parse("2026-11-30T22:59:59Z"))
        register(Instant.parse("2026-11-30T23:00:00Z"))
        register(Instant.parse("2026-12-10T22:59:59Z"))
        register(Instant.parse("2026-12-10T23:00:00Z"))

        // When
        val body = body()

        // Then
        assertThat(body["errors"].asInt()).isEqualTo(2)
        assertThat(body["tags"].single()["errors"].asInt()).isEqualTo(2)
    }

    @Test
    fun givenAnotherOwnersData_whenErrorsByTag_thenIgnoresIt() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        register(this.december, tagId("Gramática"), ownerId = other)
        register(this.november, ownerId = other)

        // When
        val body = body()

        // Then
        assertThat(body["errors"].asInt()).isZero()
        assertThat(body["previousErrors"].isNull).isTrue()
        assertThat(body["tags"]).isEmpty()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "from=2026-12-01&to=2026-12-10&compareTo=2026-11-10&timeZone=Europe/Madrid|compareFrom",
            "from=2026-12-12&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-10&timeZone=Europe/Madrid|to",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-10&timeZone=%2B01:00|timeZone",
        ],
    )
    fun givenAnInvalidParameter_whenErrorsByTag_thenRespondsBadRequestOnIt(
        query: String,
        field: String,
    ) {
        // When
        val result = errorsByTag(query)

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val body = json(result.response.contentAsString)
        assertThat(body["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(body["errors"][0]["field"].asText()).isEqualTo(field)
    }

    @Test
    fun givenNoSession_whenErrorsByTag_thenRespondsUnauthorized() {
        // When
        val result = errorsByTag(this.firstTenDays, session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
    }
}
