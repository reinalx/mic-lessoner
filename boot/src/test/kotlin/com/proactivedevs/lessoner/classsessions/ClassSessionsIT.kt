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
import org.springframework.http.MediaType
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
class ClassSessionsIT {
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
        this.jdbcTemplate.update("delete from lessoner.entry where class_session_id is not null")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun send(
        method: HttpMethod,
        path: String,
        body: String? = null,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ): MvcResult {
        val request =
            MockMvcRequestBuilders.request(method, path).apply {
                body?.let {
                    contentType(MediaType.APPLICATION_JSON)
                    content(it)
                }
                session?.let { cookie(it) }
                csrf?.let {
                    cookie(it)
                    header(CSRF_HEADER, it.value)
                }
            }
        return this.mockMvc.perform(request).andReturn()
    }

    private fun start(
        body: String = "{}",
        csrf: Cookie? = this.client.newCsrfCookie(),
    ) = send(HttpMethod.POST, "/api/class-sessions", body, csrf = csrf)

    private fun active() = this.client.get("/api/class-sessions/active", this.session)

    private fun insertSession(
        ownerId: String,
        endedAt: Instant? = null,
        startedAt: Instant = Instant.now().minusSeconds(60),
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

    private fun activeCount(): Int? =
        this.jdbcTemplate.queryForObject(
            "select count(*) from lessoner.class_session where ended_at is null",
            Int::class.java,
        )

    @Test
    fun start_withEmptyBody_createsAnActiveSessionWithServerTime() {
        // Given
        val before = Instant.now()

        // When
        val result = start()

        // Then
        assertThat(result.response.status).isEqualTo(201)
        val body = json(result)
        assertThat(body["title"].isNull).isTrue()
        assertThat(body["note"].isNull).isTrue()
        assertThat(body["endedAt"].isNull).isTrue()
        assertThat(
            Instant.parse(body["startedAt"].asText()),
        ).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1))
        assertThat(result.response.getHeader("Location")).endsWith("/api/class-sessions/${body["id"].asText()}")
    }

    @Test
    fun start_withTitleAndNote_storesThemTrimmed() {
        // When
        val result = start("""{"title": "  Clase con Sarah  ", "note": "Passive voice"}""")

        // Then
        assertThat(json(result)["title"].asText()).isEqualTo("Clase con Sarah")
        assertThat(json(result)["note"].asText()).isEqualTo("Passive voice")
    }

    @Test
    fun start_withBlankTitle_storesNull() {
        // When
        val result = start("""{"title": "   "}""")

        // Then
        assertThat(json(result)["title"].isNull).isTrue()
    }

    @Test
    fun start_withTooLongTitleOrNote_respondsBadRequestAndCreatesNothing() {
        // When
        val longTitle = start("""{"title": "${"a".repeat(121)}"}""")
        val longNote = start("""{"note": "${"a".repeat(1001)}"}""")

        // Then
        assertThat(longTitle.response.status).isEqualTo(400)
        assertThat(json(longTitle)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(longTitle)["errors"][0]["field"].asText()).isEqualTo("title")
        assertThat(longNote.response.status).isEqualTo(400)
        assertThat(json(longNote)["errors"][0]["field"].asText()).isEqualTo("note")
        assertThat(activeCount()).isZero()
    }

    @Test
    fun getActive_withActiveSession_respondsOk() {
        // Given
        val started = json(start("""{"title": "Clase con Sarah"}"""))

        // When
        val result = active()

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)).isEqualTo(started)
    }

    @Test
    fun getActive_withoutActiveSession_respondsNoContent() {
        // Given
        insertSession(TestAuth.OWNER_ID, endedAt = Instant.now())

        // When
        val result = active()

        // Then
        assertThat(result.response.status).isEqualTo(204)
        assertThat(result.response.contentAsString).isEmpty()
    }

    @Test
    fun getActive_withForgottenSession_stillReturnsItOpen() {
        // Given
        insertSession(TestAuth.OWNER_ID, startedAt = Instant.now().minusSeconds(4 * 3600))

        // When
        val result = active()

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["endedAt"].isNull).isTrue()
    }

    @Test
    fun start_withActiveSession_respondsConflictWithTheActiveOne() {
        // Given
        start("""{"title": "Clase con Sarah"}""")

        // When
        val result = start("""{"title": "Otra"}""")

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(result.response.contentType).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
        assertThat(json(result)["code"].asText()).isEqualTo("CLASS_SESSION_ALREADY_ACTIVE")
        val conflicting = json(result)["details"]["activeSession"]
        val active = json(active())
        assertThat(conflicting["id"]).isEqualTo(active["id"])
        assertThat(conflicting["title"]).isEqualTo(active["title"])
        assertThat(conflicting["note"]).isEqualTo(active["note"])
        assertThat(
            Instant.parse(conflicting["startedAt"].asText()),
        ).isEqualTo(Instant.parse(active["startedAt"].asText()))
        assertThat(conflicting["endedAt"].isNull).isTrue()
        assertThat(activeCount()).isEqualTo(1)
    }

    @Test
    fun start_withFinishActive_finishesTheActiveOneAtTheStartOfTheNew() {
        // Given
        val previous = UUID.fromString(json(start("""{"title": "Clase con Sarah"}"""))["id"].asText())

        // When
        val result = start("""{"title": "Clase con Tom", "finishActive": true}""")

        // Then
        assertThat(result.response.status).isEqualTo(201)
        assertThat(json(result)["title"].asText()).isEqualTo("Clase con Tom")
        assertThat(endedAtOf(previous)).isEqualTo(Instant.parse(json(result)["startedAt"].asText()))
        assertThat(activeCount()).isEqualTo(1)
        assertThat(json(active())["id"]).isEqualTo(json(result)["id"])
    }

    @Test
    fun start_withFinishActiveAndNoActiveSession_justStartsTheNewOne() {
        // Given
        val finished = insertSession(TestAuth.OWNER_ID, endedAt = Instant.now().minusSeconds(30))

        // When
        val result = start("""{"finishActive": true}""")

        // Then
        assertThat(result.response.status).isEqualTo(201)
        assertThat(endedAtOf(finished)).isNotNull()
    }

    @Test
    fun start_twiceAtTheSameTime_createsOneAndRespondsConflictToTheOther() {
        // Given
        val csrf = this.client.newCsrfCookie()
        val executor = Executors.newFixedThreadPool(2)

        // When
        val results =
            try {
                executor
                    .invokeAll(List(2) { Callable { start(csrf = csrf) } })
                    .map { it.get() }
            } finally {
                executor.shutdown()
            }

        // Then
        assertThat(results.map { it.response.status }).containsExactlyInAnyOrder(201, 409)
        assertThat(activeCount()).isEqualTo(1)
    }

    @Test
    fun update_activeSession_replacesTitleAndNoteKeepingTimes() {
        // Given
        val started = json(start())

        // When
        val result =
            send(
                HttpMethod.PATCH,
                "/api/class-sessions/${started["id"].asText()}",
                """{"title": "Clase con Sarah", "note": "Deberes: unit 4"}""",
            )

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["title"].asText()).isEqualTo("Clase con Sarah")
        assertThat(json(result)["note"].asText()).isEqualTo("Deberes: unit 4")
        assertThat(json(result)["startedAt"]).isEqualTo(started["startedAt"])
        assertThat(json(active())["title"].asText()).isEqualTo("Clase con Sarah")
    }

    @Test
    fun update_withNullTitle_removesIt() {
        // Given
        val started = json(start("""{"title": "Clase con Sarah"}"""))

        // When
        val result = send(HttpMethod.PATCH, "/api/class-sessions/${started["id"].asText()}", """{"title": null}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["title"].isNull).isTrue()
    }

    @Test
    fun update_finishedSession_changesTitleKeepingEndTime() {
        // Given
        val endedAt = Instant.parse("2026-10-13T11:00:00Z")
        val id = insertSession(TestAuth.OWNER_ID, endedAt = endedAt, startedAt = Instant.parse("2026-10-13T10:00:00Z"))

        // When
        val result = send(HttpMethod.PATCH, "/api/class-sessions/$id", """{"title": "Clase con Tom"}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["title"].asText()).isEqualTo("Clase con Tom")
        assertThat(Instant.parse(json(result)["endedAt"].asText())).isEqualTo(endedAt)
    }

    @Test
    fun update_unknownSession_respondsNotFound() {
        // When
        val result = send(HttpMethod.PATCH, "/api/class-sessions/${UUID.randomUUID()}", "{}")

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
    }

    @Test
    fun update_sessionOfAnotherOwner_respondsNotFoundAndKeepsIt() {
        // Given
        val foreign = insertSession(UUID.randomUUID().toString())

        // When
        val result = send(HttpMethod.PATCH, "/api/class-sessions/$foreign", """{"title": "Mine now"}""")

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("RESOURCE_NOT_FOUND")
        assertThat(
            this.jdbcTemplate.queryForObject(
                "select title from lessoner.class_session where id = ?",
                String::class.java,
                foreign,
            ),
        ).isNull()
    }

    @Test
    fun update_withTooLongTitle_respondsBadRequestAndKeepsTheSession() {
        // Given
        val started = json(start("""{"title": "Clase con Sarah"}"""))

        // When
        val result =
            send(
                HttpMethod.PATCH,
                "/api/class-sessions/${started["id"].asText()}",
                """{"title": "${"a".repeat(121)}"}""",
            )

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(active())["title"].asText()).isEqualTo("Clase con Sarah")
    }

    @Test
    fun otherOwnerActiveSession_doesNotAffectTheOwner() {
        // Given
        insertSession(UUID.randomUUID().toString())

        // When
        val current = active()
        val started = start()

        // Then
        assertThat(current.response.status).isEqualTo(204)
        assertThat(started.response.status).isEqualTo(201)
    }

    @Test
    fun anyOperation_withoutSession_respondsUnauthenticated() {
        // When
        val results =
            listOf(
                send(HttpMethod.POST, "/api/class-sessions", "{}", session = null),
                send(HttpMethod.GET, "/api/class-sessions/active", session = null),
                send(HttpMethod.PATCH, "/api/class-sessions/${UUID.randomUUID()}", "{}", session = null),
            )

        // Then
        results.forEach {
            assertThat(it.response.status).isEqualTo(401)
            assertThat(json(it)["code"].asText()).isEqualTo("UNAUTHENTICATED")
        }
    }

    @Test
    fun postAndPatch_withoutCsrfToken_respondForbiddenAndChangeNothing() {
        // Given
        val started = json(start())

        // When
        val post = send(HttpMethod.POST, "/api/class-sessions", "{}", csrf = null)
        val patch =
            send(HttpMethod.PATCH, "/api/class-sessions/${started["id"].asText()}", """{"title": "x"}""", csrf = null)

        // Then
        assertThat(post.response.status).isEqualTo(403)
        assertThat(json(post)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(patch.response.status).isEqualTo(403)
        assertThat(json(active())["title"].isNull).isTrue()
    }
}
