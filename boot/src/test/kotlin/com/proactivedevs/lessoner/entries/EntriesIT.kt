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
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@IntegrationTest
class EntriesIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var client: AuthClient
    private lateinit var session: Cookie
    private val key = UUID.randomUUID().toString()

    @BeforeEach
    fun logIn() {
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun register(
        body: String,
        key: String? = this.key,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ): MvcResult =
        this.client.post(
            "/api/entries",
            session,
            body,
            headers = key?.let { mapOf("Idempotency-Key" to it) } ?: emptyMap(),
            csrf = csrf,
        )

    private fun body(
        original: String = "I have 30 years",
        corrected: String = "I am 30 years old",
        extra: String = "",
    ) = """{"originalText": "$original", "correctedText": "$corrected"$extra}"""

    private fun explanation(text: String) = ",\"explanation\": \"$text\""

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun countRows(key: String = this.key) =
        this.jdbcTemplate.queryForObject(
            "select count(*) from lessoner.entry where idempotency_key = ?::uuid",
            Int::class.java,
            key,
        )

    @Test
    fun register_withBothTexts_createsAPendingEntryOfTheOwnerWithTheDateOfNow() {
        val before = Instant.now()

        // When
        val result = register(body())

        // Then
        assertThat(result.response.status).isEqualTo(201)
        val entry = json(result)
        assertThat(entry["originalText"].asText()).isEqualTo("I have 30 years")
        assertThat(entry["correctedText"].asText()).isEqualTo("I am 30 years old")
        assertThat(entry["explanation"].isNull).isTrue()
        assertThat(entry["pending"].asBoolean()).isTrue()
        val occurredAt = Instant.parse(entry["occurredAt"].asText())
        assertThat(occurredAt).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1))
        assertThat(entry["createdAt"].asText()).isEqualTo(entry["occurredAt"].asText())
        assertThat(entry["updatedAt"].asText()).isEqualTo(entry["occurredAt"].asText())
        val ownerId =
            this.jdbcTemplate.queryForObject(
                "select owner_id::text from lessoner.entry where id = ?::uuid",
                String::class.java,
                entry["id"].asText(),
            )
        assertThat(ownerId).isEqualTo(TestAuth.OWNER_ID)
    }

    @Test
    fun register_withExplanation_createsACompleteEntry() {
        // When
        val entry = json(register(body(extra = explanation("Age goes with the verb to be"))))

        // Then
        assertThat(entry["explanation"].asText()).isEqualTo("Age goes with the verb to be")
        assertThat(entry["pending"].asBoolean()).isFalse()
    }

    @Test
    fun register_withSurroundingSpaces_trimsThemAndTreatsBlankExplanationAsAbsent() {
        // When
        val entry = json(register(body(original = "  I have 30 years  ", extra = explanation("   "))))

        // Then
        assertThat(entry["originalText"].asText()).isEqualTo("I have 30 years")
        assertThat(entry["explanation"].isNull).isTrue()
    }

    @Test
    fun register_withBlankOrTooLongFields_respondsBadRequestAndCreatesNothing() {
        // When
        val blank = register(body(original = "  ", corrected = ""))
        val tooLong = register(body(extra = ""","explanation": "${"a".repeat(2001)}""""))
        val longText = register(body(original = "a".repeat(501)))

        // Then
        assertThat(blank.response.status).isEqualTo(400)
        assertThat(json(blank)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        val blankFields = json(blank)["errors"].map { it["field"].asText() }.toSet()
        assertThat(blankFields).containsExactlyInAnyOrder("originalText", "correctedText")
        assertThat(tooLong.response.status).isEqualTo(400)
        assertThat(json(tooLong)["errors"][0]["field"].asText()).isEqualTo("explanation")
        assertThat(longText.response.status).isEqualTo(400)
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withOccurredAtInTheBody_ignoresIt() {
        // When
        val entry = json(register(body(extra = ",\"occurredAt\": \"2020-01-01T00:00:00Z\", \"unknown\": 1")))

        // Then
        assertThat(Instant.parse(entry["occurredAt"].asText())).isAfter(Instant.now().minus(Duration.ofMinutes(1)))
    }

    @Test
    fun register_repeatingKeyAndContent_respondsOkWithTheSameEntryAndOneRow() {
        // Given
        val first = register(body())

        // When
        val second = register(body(original = " I have 30 years "))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)).isEqualTo(json(first))
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun register_repeatingKeyWithOtherContent_respondsConflictAndKeepsTheEntry() {
        // Given
        register(body())

        // When
        val result = register(body(corrected = "I'm 30"))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED")
        val stored =
            this.jdbcTemplate.queryForObject(
                "select corrected_text from lessoner.entry where idempotency_key = ?::uuid",
                String::class.java,
                this.key,
            )
        assertThat(stored).isEqualTo("I am 30 years old")
    }

    @Test
    fun register_withSimultaneousRequestsOfTheSameKey_createsOneEntry() {
        // Given
        val pool = Executors.newFixedThreadPool(5)
        val csrfs = List(5) { this.client.newCsrfCookie() }

        // When
        val statuses =
            try {
                pool
                    .invokeAll(csrfs.map { csrf -> Callable { register(body(), csrf = csrf).response.status } })
                    .map { it.get() }
            } finally {
                pool.shutdown()
            }

        // Then
        assertThat(statuses.count { it == 201 }).isEqualTo(1)
        assertThat(statuses.count { it == 200 }).isEqualTo(4)
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun register_withoutKeyOrWithAnInvalidOne_respondsBadRequestNamingTheHeader() {
        // When
        val missing = register(body(), key = null)
        val invalid = register(body(), key = "abc")

        // Then
        listOf(missing, invalid).forEach {
            assertThat(it.response.status).isEqualTo(400)
            assertThat(json(it)["code"].asText()).isEqualTo("VALIDATION_ERROR")
            assertThat(json(it)["errors"][0]["field"].asText()).isEqualTo("Idempotency-Key")
        }
    }

    @Test
    fun register_withKeyUsedByOtherOwner_createsANewEntry() {
        // Given
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint) values (?, ?, 'x', 'y', now(), now(), now(), ?, ?)",
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.fromString(this.key),
            "0".repeat(64),
        )

        // When
        val result = register(body())

        // Then
        assertThat(result.response.status).isEqualTo(201)
        assertThat(countRows()).isEqualTo(2)
    }

    @Test
    fun register_withoutSession_respondsUnauthorizedAndCreatesNothing() {
        // When
        val result = register(body(), session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withoutCsrfToken_respondsForbiddenAndCreatesNothing() {
        // When
        val result = register(body(), csrf = null)

        // Then
        assertThat(result.response.status).isEqualTo(403)
        assertThat(json(result)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(countRows()).isZero()
    }
}
