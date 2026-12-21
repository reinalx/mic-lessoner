package com.proactivedevs.lessoner.practice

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
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

@IntegrationTest
class PracticeSummaryIT {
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
    private val otherOwner = OwnerId(UUID.randomUUID())
    private val now = Instant.now()
    private val tenDaysAgo = this.now.minus(Duration.ofDays(10))

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.practice_test")
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun entry(
        ownerId: OwnerId = this.owner,
        type: EntryType = EntryType.ERROR,
        createdAt: Instant = this.tenDaysAgo,
    ): Entry =
        Entry
            .register(
                ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                emptySet(),
                null,
                createdAt,
                type = type,
            ).also {
                this.transactionTemplate.executeWithoutResult { _ ->
                    this.entryRepository.insertIfAbsent(
                        it,
                        IdempotencyKey(UUID.randomUUID()),
                        RequestFingerprint.of(it.id.value.toString()),
                    )
                }
            }

    private fun practiced(
        entry: Entry,
        dueAt: Instant,
        mastered: Boolean = false,
    ) {
        this.jdbcTemplate.update(
            "insert into lessoner.review_item (entry_id, owner_id, level, mastered, reviewed_at, due_at) " +
                "values (?, ?, 5, ?, ?, ?)",
            entry.id.value,
            entry.ownerId.value,
            mastered,
            Timestamp.from(dueAt.minus(Duration.ofDays(30))),
            Timestamp.from(dueAt),
        )
    }

    private fun practiceTest(
        ownerId: OwnerId = this.owner,
        answered: Int = 0,
        lastAnsweredAt: Instant? = null,
        endedAt: Instant? = null,
    ): UUID =
        UUID.randomUUID().also {
            this.jdbcTemplate.update(
                "insert into lessoner.practice_test " +
                    "(id, owner_id, started_at, questions, answered, last_answered_at, ended_at) " +
                    "values (?, ?, ?, 20, ?, ?, ?)",
                it,
                ownerId.value,
                Timestamp.from(this.tenDaysAgo),
                answered,
                lastAnsweredAt?.let(Timestamp::from),
                endedAt?.let(Timestamp::from),
            )
        }

    private fun finishedClass(
        endedDaysAgo: Long,
        ownerId: OwnerId = this.owner,
    ) {
        val endedAt = this.now.minus(Duration.ofDays(endedDaysAgo))
        ClassSession(ClassSessionId.new(), ownerId, null, null, endedAt.minusSeconds(3600), endedAt)
            .also(this.classSessionRepository::save)
    }

    private fun classInProgress() {
        ClassSession(ClassSessionId.new(), this.owner, null, null, this.now.minusSeconds(600))
            .also(this.classSessionRepository::save)
    }

    private fun summary(
        query: String = "timeZone=Europe/Madrid",
        session: Cookie? = this.session,
    ) = this.client.get("/api/practice/summary?$query", session)

    private fun summaryBody(query: String = "timeZone=Europe/Madrid"): JsonNode {
        val result = summary(query)
        assertThat(result.response.status).isEqualTo(200)
        return this.objectMapper.readTree(result.response.contentAsString)
    }

    @Test
    fun givenNoEntries_whenSummary_thenEverythingIsZeroAndNull() {
        // When
        val body = summaryBody()

        // Then
        listOf("totalEntries", "dueEntries", "newEntries", "recallEntries", "masteredEntries")
            .forEach { assertThat(body[it].asInt()).isZero() }
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isZero()
        assertThat(body["reminder"].asBoolean()).isFalse()
        assertThat(body["nextReview"].isNull).isTrue()
        assertThat(body["inProgressTest"].isNull).isTrue()
    }

    @Test
    fun givenNewDueOverdueAndMasteredEntries_whenSummary_thenCountsThem() {
        // Given
        entry()
        entry(type = EntryType.IMPROVEMENT)
        practiced(entry(), dueAt = this.now.minus(Duration.ofDays(1)))
        practiced(entry(), dueAt = this.now.minus(Duration.ofDays(9)))
        practiced(entry(), dueAt = this.now.plus(Duration.ofDays(3)))
        practiced(entry(), dueAt = this.now.plus(Duration.ofDays(2)), mastered = true)
        practiced(entry(), dueAt = this.now.minus(Duration.ofDays(1)), mastered = true)
        entry(ownerId = this.otherOwner)
        practiceTest(ownerId = this.otherOwner, answered = 4)
        finishedClass(endedDaysAgo = 1, ownerId = this.otherOwner)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["totalEntries"].asInt()).isEqualTo(7)
        assertThat(body["dueEntries"].asInt()).isEqualTo(5)
        assertThat(body["newEntries"].asInt()).isEqualTo(2)
        assertThat(body["recallEntries"].asInt()).isEqualTo(3)
        assertThat(body["masteredEntries"].asInt()).isEqualTo(2)
        assertThat(body["inProgressTest"].isNull).isTrue()
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isZero()
    }

    @Test
    fun givenJustRegisteredEntry_whenSummary_thenItIsNewAndDue() {
        // Given
        entry(createdAt = this.now)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["newEntries"].asInt()).isEqualTo(1)
        assertThat(body["dueEntries"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenTwoClassesSinceTheLastAnswerAndSomethingDue_whenSummary_thenItIsTimeToReview() {
        // Given
        entry()
        practiceTest(lastAnsweredAt = this.now.minus(Duration.ofDays(5)), endedAt = this.now.minus(Duration.ofDays(5)))
        finishedClass(endedDaysAgo = 8)
        finishedClass(endedDaysAgo = 3)
        finishedClass(endedDaysAgo = 1)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isEqualTo(2)
        assertThat(body["reminder"].asBoolean()).isTrue()
    }

    @Test
    fun givenOnlyOneClassSinceTheLastAnswer_whenSummary_thenItIsNotTimeToReview() {
        // Given
        entry()
        practiceTest(lastAnsweredAt = this.now.minus(Duration.ofDays(5)), endedAt = this.now.minus(Duration.ofDays(5)))
        finishedClass(endedDaysAgo = 1)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isEqualTo(1)
        assertThat(body["reminder"].asBoolean()).isFalse()
    }

    @Test
    fun givenTwoClassesAndAClassInProgress_whenSummary_thenItIsNotTimeToReview() {
        // Given
        entry()
        finishedClass(endedDaysAgo = 3)
        finishedClass(endedDaysAgo = 1)
        classInProgress()

        // When
        val body = summaryBody()

        // Then
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isEqualTo(2)
        assertThat(body["reminder"].asBoolean()).isFalse()
    }

    @Test
    fun givenNothingToReviewAndThreeClasses_whenSummary_thenItIsNotTimeToReview() {
        // Given
        practiced(entry(), dueAt = this.now.plus(Duration.ofDays(5)))
        finishedClass(endedDaysAgo = 3)
        finishedClass(endedDaysAgo = 2)
        finishedClass(endedDaysAgo = 1)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isEqualTo(3)
        assertThat(body["reminder"].asBoolean()).isFalse()
    }

    @Test
    fun givenNothingEverAnswered_whenSummary_thenCountsClassesFromTheFirstEntry() {
        // Given
        entry()
        finishedClass(endedDaysAgo = 12)
        finishedClass(endedDaysAgo = 4)
        finishedClass(endedDaysAgo = 1)

        // When
        val body = summaryBody()

        // Then
        assertThat(body["finishedClassesSinceLastPractice"].asInt()).isEqualTo(2)
        assertThat(body["reminder"].asBoolean()).isTrue()
    }

    @Test
    fun givenATestInProgress_whenSummary_thenIncludesItWithoutChangingTheCounts() {
        // Given
        entry()
        val id = practiceTest(answered = 7, lastAnsweredAt = this.now.minusSeconds(60))

        // When
        val body = summaryBody()

        // Then
        assertThat(body["inProgressTest"]["id"].asText()).isEqualTo(id.toString())
        assertThat(body["inProgressTest"]["answered"].asInt()).isEqualTo(7)
        assertThat(body["inProgressTest"]["questions"].asInt()).isEqualTo(20)
        assertThat(body["dueEntries"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenUpToDate_whenSummary_thenGivesTheNextReviewDayInTheZone() {
        // Given
        val zone = ZoneId.of("Europe/Madrid")
        val dueDay = LocalDate.now(zone).plusDays(3)
        val dueAt = dueDay.atTime(12, 0).atZone(zone).toInstant()
        practiced(entry(), dueAt = dueAt)
        practiced(entry(), dueAt = dueAt.plus(1, ChronoUnit.HOURS))
        practiced(entry(), dueAt = dueAt.plus(Duration.ofDays(2)))

        // When
        val body = summaryBody()

        // Then
        assertThat(body["nextReview"]["date"].asText()).isEqualTo(dueDay.toString())
        assertThat(body["nextReview"]["entries"].asInt()).isEqualTo(2)
    }

    @Test
    fun givenSomethingDueToday_whenSummary_thenThereIsNoNextReview() {
        // Given
        entry()
        practiced(entry(), dueAt = this.now.plus(Duration.ofDays(5)))

        // When / Then
        assertThat(summaryBody()["nextReview"].isNull).isTrue()
    }

    @Test
    fun givenAnEntryDueAtTheStartOfTheDayInMadrid_whenSummaryInLondon_thenTheDayDependsOnTheZone() {
        // Given
        val madrid = ZoneId.of("Europe/Madrid")
        val dueAt =
            LocalDate
                .now(madrid)
                .plusDays(1)
                .atTime(0, 30)
                .atZone(madrid)
                .toInstant()
        practiced(entry(), dueAt = dueAt)

        // When
        val inMadrid = summaryBody("timeZone=Europe/Madrid")
        val inLondon = summaryBody("timeZone=Europe/London")

        // Then
        assertThat(inMadrid["dueEntries"].asInt()).isZero()
        assertThat(inLondon["dueEntries"].asInt()).isEqualTo(
            if (dueAt.atZone(ZoneId.of("Europe/London")).toLocalDate() <=
                LocalDate.now(ZoneId.of("Europe/London"))
            ) {
                1
            } else {
                0
            },
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "timeZone=%2B01:00", "timeZone=Marte/Olympus"])
    fun givenAMissingOrInvalidTimeZone_whenSummary_thenRespondsBadRequestOnIt(query: String) {
        // When
        val result = summary(query)

        // Then
        assertThat(result.response.status).isEqualTo(400)
        val body = this.objectMapper.readTree(result.response.contentAsString)
        assertThat(body["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(body["errors"][0]["field"].asText()).isEqualTo("timeZone")
    }

    @Test
    fun givenNoSession_whenSummary_thenRespondsUnauthorized() {
        assertThat(summary(session = null).response.status).isEqualTo(401)
    }
}
