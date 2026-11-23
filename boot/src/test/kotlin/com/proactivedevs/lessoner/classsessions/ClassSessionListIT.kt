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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.sql.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@IntegrationTest
class ClassSessionListIT {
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

    private fun list(
        query: String = "timeZone=Europe/Madrid",
        session: Cookie? = this.session,
    ) = this.client.get("/api/class-sessions?$query", session)

    private fun listBody(query: String = "timeZone=Europe/Madrid"): JsonNode {
        val result = list(query)
        assertThat(result.response.status).isEqualTo(200)
        return json(result)
    }

    private fun ids(body: JsonNode): List<String> = body["items"].map { it["session"]["id"].asText() }

    private fun months(body: JsonNode): List<Pair<String, Int>> =
        body["months"].map { it["month"].asText() to it["classCount"].asInt() }

    private fun insertSession(
        startedAt: Instant,
        ownerId: String = TestAuth.OWNER_ID,
        endedAt: Instant? = startedAt.plus(1, ChronoUnit.HOURS),
        id: UUID = UUID.randomUUID(),
    ): String {
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            ownerId,
            Timestamp.from(startedAt),
            endedAt?.let(Timestamp::from),
        )
        return id.toString()
    }

    private fun startClass(): String = json(this.client.post("/api/class-sessions", this.session, "{}"))["id"].asText()

    private fun finish(id: String): MvcResult {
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
    ) {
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
    }

    private fun octoberAt(day: Int) = Instant.parse("2026-10-%02dT18:00:00Z".format(day))

    @Test
    fun list_ordersFromTheMostRecentToTheOldestWithoutTheClassInProgress() {
        // Given
        val first = insertSession(octoberAt(1))
        val third = insertSession(octoberAt(13))
        val second = insertSession(octoberAt(8))
        insertSession(octoberAt(14), endedAt = null)

        // When
        val body = listBody()

        // Then
        assertThat(ids(body)).containsExactly(third, second, first)
        assertThat(body["totalElements"].asInt()).isEqualTo(3)
        assertThat(body["items"][0]["session"]["endedAt"].isNull).isFalse()
    }

    @Test
    fun list_ofClassesStartedAtTheSameTime_breaksTheTieWithTheIdDescending() {
        // Given
        val low = insertSession(octoberAt(1), id = UUID.fromString("00000000-0000-0000-0000-000000000001"))
        val high = insertSession(octoberAt(1), id = UUID.fromString("00000000-0000-0000-0000-000000000002"))

        // When / Then
        assertThat(ids(listBody())).containsExactly(high, low)
    }

    @Test
    fun list_ofAClassOfTheFlowStartRegisterFinish_countsItsEntriesAndMatchesItsSummary() {
        // Given
        val id = startClass()
        registerEntry("one", "Because", "Gramática")
        registerEntry("two", "Because", "Gramática", "Vocabulario")
        registerEntry("three", "Because", "Preposiciones")
        registerEntry("four", "Because", "Vocabulario")
        registerEntry("five", "Because")
        registerEntry("six", null, "Vocabulario")
        finish(id)

        // When
        val item = listBody()["items"][0]

        // Then
        assertThat(item["session"]["id"].asText()).isEqualTo(id)
        assertThat(item["entryCount"].asInt()).isEqualTo(6)
        assertThat(item["errorCount"].asInt()).isEqualTo(6)
        assertThat(item["improvementCount"].asInt()).isZero()
        assertThat(item["pendingCount"].asInt()).isEqualTo(2)
        assertThat(item.has("topTags")).isFalse()
        assertThat(item).isEqualTo(overviewOf(json(this.client.get("/api/class-sessions/$id/summary", this.session))))
    }

    @Test
    fun list_comparesEveryItemWithTheSummaryOfItsClass() {
        // Given
        val first = startClass()
        registerEntry("one", "Because", "Gramática")
        registerEntry("two", null)
        finish(first)
        val second = startClass()
        registerEntry("three", "Because", "Vocabulario", "Gramática")
        finish(second)
        insertSession(octoberAt(1))

        // When
        val items = listBody()["items"]

        // Then
        assertThat(items).hasSize(3)
        items.forEach {
            val summary =
                json(this.client.get("/api/class-sessions/${it["session"]["id"].asText()}/summary", this.session))
            assertThat(it).isEqualTo(overviewOf(summary))
        }
    }

    private fun overviewOf(summary: JsonNode): JsonNode =
        (summary.deepCopy<com.fasterxml.jackson.databind.node.ObjectNode>()).apply {
            remove("topTags")
        }

    @Test
    fun list_ofAClassWithoutEntries_hasEveryCounterAtZero() {
        // Given
        insertSession(octoberAt(1))

        // When
        val item = listBody()["items"][0]

        // Then
        assertThat(item["durationMinutes"].asInt()).isEqualTo(60)
        assertThat(listOf("entryCount", "errorCount", "improvementCount", "pendingCount").map { item[it].asInt() })
            .containsOnly(0)
    }

    @Test
    fun list_withoutFinishedClasses_isEmpty() {
        // Given
        insertSession(octoberAt(1), endedAt = null)

        // When
        val body = listBody()

        // Then
        assertThat(body["items"]).isEmpty()
        assertThat(body["months"]).isEmpty()
        assertThat(body["totalElements"].asInt()).isZero()
        assertThat(body["totalPages"].asInt()).isZero()
    }

    @Test
    fun list_with45Classes_pagesThemWithoutRepeating() {
        // Given
        val base = Instant.parse("2026-10-14T18:00:00Z")
        val all = (0L until 45L).map { insertSession(base.minus(it, ChronoUnit.DAYS)) }

        // When
        val first = listBody()
        val second = listBody("timeZone=Europe/Madrid&page=1")
        val last = listBody("timeZone=Europe/Madrid&page=2")
        val beyond = listBody("timeZone=Europe/Madrid&page=3")

        // Then
        assertThat(ids(first)).containsExactlyElementsOf(all.subList(0, 20))
        assertThat(ids(second)).containsExactlyElementsOf(all.subList(20, 40))
        assertThat(ids(last)).containsExactlyElementsOf(all.subList(40, 45))
        assertThat(listOf(first, second, last).map { it["totalElements"].asInt() to it["totalPages"].asInt() })
            .containsOnly(45 to 3)
        assertThat(listOf(first, second).map { it["page"].asInt() to it["size"].asInt() })
            .containsExactly(0 to 20, 1 to 20)
        assertThat(beyond["items"]).isEmpty()
        assertThat(beyond["months"]).isEmpty()
    }

    @Test
    fun list_withAnExplicitSize_usesIt() {
        // Given
        (1..5).forEach { insertSession(octoberAt(it)) }

        // When
        val body = listBody("timeZone=Europe/Madrid&size=2")

        // Then
        assertThat(body["items"]).hasSize(2)
        assertThat(body["size"].asInt()).isEqualTo(2)
        assertThat(body["totalPages"].asInt()).isEqualTo(3)
    }

    @Test
    fun list_withAMonthSplitBetweenTwoPages_givesTheSameTotalInBoth() {
        // Given
        listOf(2, 9).forEach { insertSession(Instant.parse("2026-11-%02dT18:00:00Z".format(it))) }
        (1..4).forEach { insertSession(octoberAt(it * 5)) }

        // When
        val first = listBody("timeZone=Europe/Madrid&size=5")
        val second = listBody("timeZone=Europe/Madrid&size=5&page=1")

        // Then
        assertThat(months(first)).containsExactly("2026-11" to 2, "2026-10" to 4)
        assertThat(months(second)).containsExactly("2026-10" to 4)
        assertThat(first["items"]).hasSize(5)
        assertThat(second["items"]).hasSize(1)
    }

    @Test
    fun list_withAClassStartedOnTheLastNightOfOctoberInUtc_countsItInNovemberInMadridAndInOctoberInUtc() {
        // Given
        insertSession(Instant.parse("2026-10-31T23:30:00Z"))
        insertSession(Instant.parse("2026-10-20T18:00:00Z"))

        // When
        val madrid = listBody("timeZone=Europe/Madrid")
        val utc = listBody("timeZone=UTC")

        // Then
        assertThat(months(madrid)).containsExactly("2026-11" to 1, "2026-10" to 1)
        assertThat(months(utc)).containsExactly("2026-10" to 2)
    }

    @Test
    fun list_ignoresTheClassesOfOtherOwners() {
        // Given
        val other = UUID.randomUUID().toString()
        insertSession(octoberAt(3), ownerId = other)
        insertSession(octoberAt(4), ownerId = other)
        insertSession(octoberAt(5), ownerId = other)
        val mine = listOf(insertSession(octoberAt(1)), insertSession(octoberAt(2)))

        // When
        val body = listBody()

        // Then
        assertThat(ids(body)).containsExactly(mine[1], mine[0])
        assertThat(body["totalElements"].asInt()).isEqualTo(2)
        assertThat(months(body)).containsExactly("2026-10" to 2)
    }

    @ParameterizedTest
    @CsvSource(
        "timeZone=Europe/Atlantis,timeZone",
        "timeZone=%2B02:00,timeZone",
        "timeZone=Z,timeZone",
        "page=0,timeZone",
        "timeZone=UTC&size=0,size",
        "timeZone=UTC&size=51,size",
        "timeZone=UTC&size=abc,size",
        "timeZone=UTC&page=-1,page",
        "timeZone=UTC&page=abc,page",
    )
    fun list_withInvalidParameters_respondsBadRequestOnTheOffendingOne(
        query: String,
        field: String,
    ) {
        // When
        val result = list(query)

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val body = json(result)
        assertThat(body["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(body["errors"].map { it["field"].asText() }).contains(field)
    }

    @Test
    fun list_withoutTimeZone_respondsBadRequest() {
        // When
        val result = this.client.get("/api/class-sessions", this.session)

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
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun list_ofAClassWithAnImprovement_countsItAsImprovementAndMatchesItsSummary() {
        // Given
        val id = startClass()
        registerEntry("one", "Because", "Gramática")
        registerEntry("two", "Because", "Gramática", type = "IMPROVEMENT")
        finish(id)

        // When
        val item = listBody()["items"][0]

        // Then
        assertThat(item["errorCount"].asInt()).isEqualTo(1)
        assertThat(item["improvementCount"].asInt()).isEqualTo(1)
        assertThat(item).isEqualTo(overviewOf(json(this.client.get("/api/class-sessions/$id/summary", this.session))))
    }
}
