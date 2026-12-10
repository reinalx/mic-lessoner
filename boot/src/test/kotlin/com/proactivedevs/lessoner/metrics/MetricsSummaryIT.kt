package com.proactivedevs.lessoner.metrics

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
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
class MetricsSummaryIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var classSessionRepository: ClassSessionRepository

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

    private fun register(
        occurredAt: Instant,
        times: Int = 1,
        type: EntryType = EntryType.ERROR,
        classSession: ClassSession? = null,
        ownerId: OwnerId = this.owner,
    ) = repeat(times) {
        val entry =
            Entry.register(
                ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                emptySet(),
                classSession,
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

    private fun classSession(
        startedAt: Instant,
        finished: Boolean = true,
        ownerId: OwnerId = this.owner,
    ): ClassSession =
        ClassSession(
            ClassSessionId.new(),
            ownerId,
            null,
            null,
            startedAt,
            if (finished) startedAt.plusSeconds(3600) else null,
        ).also(this.classSessionRepository::save)

    private fun summary(
        query: String,
        session: Cookie? = this.session,
    ) = this.client.get("/api/metrics/summary?$query", session)

    private fun summaryBody(query: String = this.firstTenDays): JsonNode {
        val result = summary(query)
        assertThat(result.response.status).isEqualTo(200)
        return this.objectMapper.readTree(result.response.contentAsString)
    }

    private fun assertIndicators(
        indicators: JsonNode,
        errors: Int,
        improvements: Int,
        classes: Int,
        errorsPerClass: String,
        errorsPerImprovement: String,
    ) {
        assertThat(indicators["errors"].asInt()).isEqualTo(errors)
        assertThat(indicators["improvements"].asInt()).isEqualTo(improvements)
        assertThat(indicators["classes"].asInt()).isEqualTo(classes)
        assertThat(indicators["errorsPerClass"].decimalValue()).isEqualByComparingTo(errorsPerClass)
        assertThat(indicators["errorsPerImprovement"].decimalValue()).isEqualByComparingTo(errorsPerImprovement)
    }

    private fun assertChange(
        change: JsonNode,
        difference: String,
        trend: String?,
    ) {
        assertThat(change["difference"].decimalValue()).isEqualByComparingTo(difference)
        assertThat(change["trend"].textValue()).isEqualTo(trend)
    }

    @Test
    fun givenAMonthInProgress_whenSummary_thenComparesItWithTheSameDaysOfThePreviousOne() {
        // Given
        register(this.december, times = 4, classSession = classSession(this.december))
        classSession(this.december)
        register(this.december, times = 3, classSession = classSession(this.december, finished = false))
        register(this.december, times = 2)
        register(this.december, times = 3, type = EntryType.IMPROVEMENT)
        register(this.november, times = 5, classSession = classSession(this.november))
        register(this.november, type = EntryType.IMPROVEMENT)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["period"]["from"].asText()).isEqualTo("2026-12-01")
        assertThat(body["period"]["to"].asText()).isEqualTo("2026-12-10")
        assertThat(body["period"]["days"].asInt()).isEqualTo(10)
        assertThat(body["comparisonPeriod"]["from"].asText()).isEqualTo("2026-11-01")
        assertThat(body["comparisonPeriod"]["to"].asText()).isEqualTo("2026-11-10")
        assertThat(body["comparisonPeriod"]["days"].asInt()).isEqualTo(10)
        assertThat(body["sameLength"].asBoolean()).isTrue()
        assertIndicators(body["current"], 9, 3, 2, "2.0", "3.0")
        assertIndicators(body["previous"], 5, 1, 1, "5.0", "5.0")
        assertChange(body["changes"]["errorsPerClass"], "-3.0", "BETTER")
        assertChange(body["changes"]["errorsPerImprovement"], "-2.0", "BETTER")
        assertChange(body["changes"]["errors"], "4", "WORSE")
        assertChange(body["changes"]["improvements"], "2", null)
        assertChange(body["changes"]["classes"], "1", null)
    }

    @Test
    fun givenErrorsAroundMidnightInMadrid_whenSummary_thenTheDayEndsAtTheClientsMidnight() {
        // Given
        register(Instant.parse("2026-12-10T22:30:00Z"))
        register(Instant.parse("2026-12-10T23:10:00Z"))

        // When
        val body = summaryBody()

        // Then
        assertThat(body["current"]["errors"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenAnEmptyComparisonPeriod_whenSummary_thenHasNothingToCompareWith() {
        // Given
        register(this.december)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["current"]["errors"].asInt()).isEqualTo(1)
        assertThat(body["current"]["errorsPerClass"].isNull).isTrue()
        assertThat(body["current"]["errorsPerImprovement"].isNull).isTrue()
        assertThat(body["previous"].isNull).isTrue()
        assertThat(body["changes"].isNull).isTrue()
    }

    @Test
    fun givenRangesOfDifferentLength_whenSummary_thenDoesNotJudgeTheErrorTotal() {
        // Given
        register(this.december, times = 2, classSession = classSession(this.december))
        register(this.november, times = 3, classSession = classSession(this.november))

        // When
        val body =
            summaryBody(
                "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Europe/Madrid",
            )

        // Then
        assertThat(body["sameLength"].asBoolean()).isFalse()
        assertChange(body["changes"]["errors"], "-1", null)
        assertChange(body["changes"]["errorsPerClass"], "-1.0", "BETTER")
        assertThat(body["changes"]["errorsPerImprovement"].isNull).isTrue()
    }

    @Test
    fun givenAnotherOwnersData_whenSummary_thenIgnoresIt() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        register(this.december, classSession = classSession(this.december, ownerId = other), ownerId = other)
        register(this.november, type = EntryType.IMPROVEMENT, ownerId = other)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["current"]["errors"].asInt()).isZero()
        assertThat(body["current"]["classes"].asInt()).isZero()
        assertThat(body["previous"].isNull).isTrue()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "from=2026-12-01&to=2026-12-10&compareTo=2026-11-10&timeZone=Europe/Madrid|compareFrom",
            "from=2026-12-12&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-10&timeZone=Europe/Madrid|to",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-10&timeZone=Marte/Olympus|timeZone",
        ],
    )
    fun givenAnInvalidParameter_whenSummary_thenRespondsBadRequestOnIt(
        query: String,
        field: String,
    ) {
        // When
        val result = summary(query)

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val body = this.objectMapper.readTree(result.response.contentAsString)
        assertThat(body["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(body["errors"][0]["field"].asText()).isEqualTo(field)
    }

    @Test
    fun givenNoSession_whenSummary_thenRespondsUnauthorized() {
        // When
        val result = summary(this.firstTenDays, session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
    }
}
