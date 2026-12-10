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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID

@IntegrationTest
class MetricsEvolutionIT {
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
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.now(zone)
    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val firstOfMonth = today.withDayOfMonth(1)

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun weeksAgo(weeks: Long): Instant = noonOf(this.monday.minusWeeks(weeks))

    private fun monthsAgo(months: Long): Instant = noonOf(this.firstOfMonth.minusMonths(months))

    private fun noonOf(day: LocalDate): Instant = day.atTime(12, 0).atZone(this.zone).toInstant()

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
        errors: Int = 0,
        finished: Boolean = true,
        ownerId: OwnerId = this.owner,
    ) {
        val classSession =
            ClassSession(
                ClassSessionId.new(),
                ownerId,
                null,
                null,
                startedAt,
                if (finished) startedAt.plusSeconds(3600) else null,
            )
        this.classSessionRepository.save(classSession)
        register(startedAt, times = errors, classSession = classSession, ownerId = ownerId)
    }

    private fun evolution(
        query: String,
        session: Cookie? = this.session,
    ) = this.client.get("/api/metrics/evolution?$query", session)

    private fun evolutionBody(
        granularity: String,
        from: LocalDate = this.monday,
    ): JsonNode {
        val result = evolution("from=$from&to=${this.today}&granularity=$granularity&timeZone=${this.zone}")
        assertThat(result.response.status).isEqualTo(200)
        return this.objectMapper.readTree(result.response.contentAsString)
    }

    private fun assertPeriod(
        period: JsonNode,
        errors: Int,
        improvements: Int,
        classes: Int,
        errorsPerClass: String?,
    ) {
        val metrics = period["metrics"]
        assertThat(metrics["errors"].asInt()).isEqualTo(errors)
        assertThat(metrics["improvements"].asInt()).isEqualTo(improvements)
        assertThat(metrics["classes"].asInt()).isEqualTo(classes)
        if (errorsPerClass == null) {
            assertThat(metrics["errorsPerClass"].isNull).isTrue()
        } else {
            assertThat(metrics["errorsPerClass"].decimalValue()).isEqualByComparingTo(errorsPerClass)
        }
    }

    @Test
    fun givenTwelveWeeksOfActivity_whenEvolution_thenEveryWeekHasItsIndicators() {
        // Given
        register(weeksAgo(20))
        register(weeksAgo(3), times = 3)
        register(weeksAgo(3), type = EntryType.IMPROVEMENT)
        classSession(weeksAgo(2))
        classSession(weeksAgo(0), errors = 4)
        classSession(weeksAgo(0), errors = 3, finished = false)

        // When
        val body = evolutionBody("WEEK")

        // Then
        val periods = body["periods"]
        assertThat(body["granularity"].asText()).isEqualTo("WEEK")
        assertThat(periods.size()).isEqualTo(12)
        assertThat(periods[0]["period"]["from"].asText()).isEqualTo(this.monday.minusWeeks(11).toString())
        assertThat(periods[11]["period"]["from"].asText()).isEqualTo(this.monday.toString())
        assertThat(periods[11]["period"]["to"].asText()).isEqualTo(this.monday.plusDays(6).toString())
        assertThat(periods[11]["period"]["days"].asInt()).isEqualTo(7)
        assertPeriod(periods[8], errors = 3, improvements = 1, classes = 0, errorsPerClass = null)
        assertPeriod(periods[9], errors = 0, improvements = 0, classes = 1, errorsPerClass = "0.0")
        assertPeriod(periods[10], errors = 0, improvements = 0, classes = 0, errorsPerClass = null)
        assertPeriod(periods[11], errors = 7, improvements = 0, classes = 1, errorsPerClass = "4.0")
        assertThat(periods.map { it["inProgress"].asBoolean() }).containsExactlyElementsOf(List(11) { false } + true)
        assertThat(periods.map { it["inSelection"].asBoolean() }).containsExactlyElementsOf(List(11) { false } + true)
        assertThat(periods[3]["block"].isNull).isTrue()
        assertThat(periods[4]["block"].asText()).isEqualTo("PREVIOUS")
        assertThat(periods[8]["block"].asText()).isEqualTo("RECENT")
    }

    @Test
    fun givenAFirstActivityMonthsAgo_whenEvolutionByMonth_thenStartsThereAndJudgesTheTrend() {
        // Given
        register(monthsAgo(5))
        classSession(monthsAgo(4), errors = 6)
        classSession(monthsAgo(1), errors = 3)

        // When
        val body = evolutionBody("MONTH", from = this.firstOfMonth.minusMonths(2))

        // Then
        val periods = body["periods"]
        assertThat(periods.size()).isEqualTo(6)
        assertThat(periods[0]["period"]["from"].asText()).isEqualTo(this.firstOfMonth.minusMonths(5).toString())
        assertThat(periods.map { it["inSelection"].asBoolean() })
            .containsExactly(false, false, false, true, true, true)
        val trend = body["trend"]
        assertThat(trend["previous"]["errorsPerClass"].decimalValue()).isEqualByComparingTo("6.0")
        assertThat(trend["recent"]["errorsPerClass"].decimalValue()).isEqualByComparingTo("3.0")
        assertThat(trend["recent"]["classes"].asInt()).isEqualTo(1)
        assertThat(trend["recent"]["period"]["from"].asText())
            .isEqualTo(this.firstOfMonth.minusMonths(2).toString())
        assertThat(trend["difference"].decimalValue()).isEqualByComparingTo("-3.0")
        assertThat(trend["trend"].asText()).isEqualTo("BETTER")
    }

    @Test
    fun givenAGapAndAnEmptyPreviousBlock_whenEvolution_thenComparesAcrossTheGapWithoutVerdict() {
        // Given
        classSession(weeksAgo(2), errors = 6)
        classSession(weeksAgo(0), errors = 6)
        classSession(weeksAgo(0), errors = 5)

        // When
        val body = evolutionBody("WEEK")

        // Then
        val periods = body["periods"]
        assertThat(periods.size()).isEqualTo(3)
        val comparison = periods[2]["comparison"]
        assertThat(comparison["period"]["from"].asText()).isEqualTo(this.monday.minusWeeks(2).toString())
        assertThat(comparison["errorsPerClass"].decimalValue()).isEqualByComparingTo("6.0")
        assertThat(comparison["difference"].decimalValue()).isEqualByComparingTo("-0.5")
        assertThat(comparison["trend"].asText()).isEqualTo("SAME")
        assertThat(periods[0]["comparison"].isNull).isTrue()
        assertThat(periods[1]["comparison"].isNull).isTrue()
        assertThat(body["trend"]["previous"]["classes"].asInt()).isZero()
        assertThat(body["trend"]["previous"]["errorsPerClass"].isNull).isTrue()
        assertThat(body["trend"]["difference"].isNull).isTrue()
        assertThat(body["trend"]["trend"].isNull).isTrue()
    }

    @Test
    fun givenAnErrorOnSundayNightInMadrid_whenEvolution_thenItBelongsToThatWeek() {
        // Given
        register(
            this.monday
                .minusDays(1)
                .atTime(23, 30)
                .atZone(this.zone)
                .toInstant(),
        )

        // When
        val periods = evolutionBody("WEEK")["periods"]

        // Then
        assertThat(periods.map { it["metrics"]["errors"].asInt() }).containsExactly(1, 0)
    }

    @Test
    fun givenNothingRegistered_whenEvolution_thenHasNoPeriodsNorVerdict() {
        // When
        val body = evolutionBody("MONTH")

        // Then
        assertThat(body["periods"].isEmpty).isTrue()
        assertThat(body["trend"]["trend"].isNull).isTrue()
    }

    @Test
    fun givenAnotherOwnersData_whenEvolution_thenIgnoresIt() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        classSession(weeksAgo(10), errors = 2, ownerId = other)
        register(weeksAgo(0), ownerId = other)
        register(weeksAgo(0))

        // When
        val periods = evolutionBody("WEEK")["periods"]

        // Then
        assertThat(periods.size()).isEqualTo(1)
        assertPeriod(periods[0], errors = 1, improvements = 0, classes = 0, errorsPerClass = null)
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "from=2026-12-01&to=2026-12-10&granularity=DAY&timeZone=Europe/Madrid|granularity",
            "from=2026-12-01&to=2026-12-10&timeZone=Europe/Madrid|granularity",
            "from=2026-12-12&to=2026-12-10&granularity=WEEK&timeZone=Europe/Madrid|to",
            "from=2026-12-01&to=2026-12-10&granularity=WEEK&timeZone=Marte/Olympus|timeZone",
        ],
    )
    fun givenAnInvalidParameter_whenEvolution_thenRespondsBadRequestOnIt(
        query: String,
        field: String,
    ) {
        // When
        val result = evolution(query)

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val body = this.objectMapper.readTree(result.response.contentAsString)
        assertThat(body["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(body["errors"][0]["field"].asText()).isEqualTo(field)
    }

    @Test
    fun givenNoSession_whenEvolution_thenRespondsUnauthorized() {
        // When
        val result = evolution("from=2026-12-01&to=2026-12-10&granularity=WEEK&timeZone=Europe/Madrid", session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
    }
}
