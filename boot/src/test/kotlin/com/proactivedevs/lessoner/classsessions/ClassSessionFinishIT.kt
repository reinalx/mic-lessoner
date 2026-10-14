package com.proactivedevs.lessoner.classsessions

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.AuthClient.Companion.CSRF_HEADER
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@IntegrationTest
class ClassSessionFinishIT {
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

    private fun finish(
        id: Any,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ): MvcResult {
        val request =
            MockMvcRequestBuilders.request(HttpMethod.POST, "/api/class-sessions/$id/finish").apply {
                session?.let { cookie(it) }
                csrf?.let {
                    cookie(it)
                    header(CSRF_HEADER, it.value)
                }
            }
        return this.mockMvc.perform(request).andReturn()
    }

    private fun active() = this.client.get("/api/class-sessions/active", this.session)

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

    private fun endedAtOf(id: UUID): Instant? =
        this.jdbcTemplate
            .queryForObject("select ended_at from lessoner.class_session where id = ?", Timestamp::class.java, id)
            ?.toInstant()

    private fun registerEntry(original: String): MvcResult =
        this.client.post(
            "/api/entries",
            this.session,
            """{"originalText": "$original", "correctedText": "corrected"}""",
            headers = mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
        )

    @Test
    fun finish_theClassInProgress_setsTheServerEndTimeAndLeavesNoActiveClass() {
        // Given
        val startedAt = Instant.now().minusSeconds(3900)
        val id = insertSession(startedAt = startedAt)
        val before = Instant.now()

        // When
        val result = finish(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val body = json(result)
        assertThat(body["id"].asText()).isEqualTo(id.toString())
        assertThat(
            Instant.parse(body["startedAt"].asText()),
        ).isEqualTo(startedAt.truncatedTo(java.time.temporal.ChronoUnit.MICROS))
        assertThat(
            Instant.parse(body["endedAt"].asText()),
        ).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1))
        assertThat(endedAtOf(id)).isNotNull()
        assertThat(active().response.status).isEqualTo(204)
    }

    @Test
    fun finish_aClassThatStayedOpenForHours_endsItNow() {
        // Given
        val id = insertSession(startedAt = Instant.now().minusSeconds(3 * 3600))
        val before = Instant.now()

        // When
        val result = finish(id)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(endedAtOf(id)).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1))
    }

    @Test
    fun finish_aClassWithoutEntries_respondsOk() {
        // When
        val result = finish(insertSession())

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["endedAt"].isNull).isFalse()
    }

    @Test
    fun finish_thenStartAnother_createsIt() {
        // Given
        finish(insertSession())

        // When
        val started = this.client.post("/api/class-sessions", this.session, "{}")

        // Then
        assertThat(started.response.status).isEqualTo(201)
        assertThat(json(active())["id"].asText()).isEqualTo(json(started)["id"].asText())
    }

    @Test
    fun finish_anAlreadyFinishedClass_respondsConflictAndKeepsItsEndTime() {
        // Given
        val endedAt = Instant.now().minusSeconds(600).truncatedTo(java.time.temporal.ChronoUnit.MICROS)
        val id = insertSession(endedAt = endedAt)

        // When
        val result = finish(id)

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("CLASS_SESSION_ALREADY_FINISHED")
        assertThat(endedAtOf(id)).isEqualTo(endedAt)
    }

    @Test
    fun finish_twiceAtTheSameTime_finishesOnceAndRespondsConflictToTheOther() {
        // Given
        val id = insertSession()
        val csrf = this.client.newCsrfCookie()
        val executor = Executors.newFixedThreadPool(2)

        // When
        val results =
            try {
                executor.invokeAll(List(2) { Callable { finish(id, csrf = csrf) } }).map { it.get() }
            } finally {
                executor.shutdown()
            }

        // Then
        assertThat(results.map { it.response.status }).containsExactlyInAnyOrder(200, 409)
        assertThat(results.map { json(it) }.single { it.has("code") }["code"].asText())
            .isEqualTo("CLASS_SESSION_ALREADY_FINISHED")
    }

    @Test
    fun finish_aClassOfAnotherOwner_respondsNotFoundAndLeavesItInProgress() {
        // Given
        val id = insertSession(ownerId = UUID.randomUUID().toString())

        // When
        val result = finish(id)

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
        assertThat(endedAtOf(id)).isNull()
    }

    @Test
    fun finish_anUnknownClass_respondsNotFound() {
        // When
        val result = finish(UUID.randomUUID())

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
    }

    @Test
    fun finish_withIdThatIsNotAUuid_respondsBadRequest() {
        // When
        val result = finish("abc")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
    }

    @Test
    fun finish_withoutSession_respondsUnauthorized() {
        // When
        val result = finish(UUID.randomUUID(), session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun finish_withoutCsrfToken_respondsForbiddenAndLeavesTheClassInProgress() {
        // Given
        val id = insertSession()

        // When
        val result = finish(id, csrf = null)

        // Then
        assertThat(result.response.status).isEqualTo(403)
        assertThat(json(result)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(endedAtOf(id)).isNull()
    }

    @Test
    fun finishWhileRegisteringAnEntry_leavesTheEntryInsideTheHoursOfItsClassOrWithoutClass() {
        // Given
        val id = insertSession()
        val pool = Executors.newFixedThreadPool(2)
        val csrf = this.client.newCsrfCookie()

        // When
        val registered =
            try {
                val finishing = pool.submit(Callable { finish(id, csrf = csrf) })
                val registering = pool.submit(Callable { registerEntry("racing") })
                finishing.get().also { assertThat(it.response.status).isEqualTo(200) }
                json(registering.get())
            } finally {
                pool.shutdown()
            }

        // Then
        val classSessionId = registered["classSessionId"]
        if (classSessionId.isNull) return
        val occurredAt = Instant.parse(registered["occurredAt"].asText())
        assertThat(classSessionId.asText()).isEqualTo(id.toString())
        assertThat(occurredAt).isBeforeOrEqualTo(endedAtOf(id))
    }
}
