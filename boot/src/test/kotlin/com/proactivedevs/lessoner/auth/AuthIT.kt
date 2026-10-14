package com.proactivedevs.lessoner.auth

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.AuthClient.Companion.CSRF_COOKIE
import com.proactivedevs.lessoner.config.AuthClient.Companion.SESSION_COOKIE
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.config.cookie
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@IntegrationTest
class AuthIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var client: AuthClient

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.jdbcTemplate.update("delete from lessoner.spring_session")
        this.client = AuthClient(this.mockMvc)
    }

    @Test
    fun logIn_withCredentials_respondsNoContentAndSetsTheSessionAndCsrfCookies() {
        val csrf = this.client.newCsrfCookie()

        // When
        val result = this.client.logIn(csrf = csrf)

        // Then
        assertThat(result.response.status).isEqualTo(204)
        assertThat(result.response.contentAsString).isEmpty()
        val session = checkNotNull(result.cookie(SESSION_COOKIE))
        assertThat(session.isHttpOnly).isTrue()
        assertThat(session.secure).isTrue()
        assertThat(session.getAttribute("SameSite")).isEqualTo("Lax")
        assertThat(session.maxAge).isEqualTo(THIRTY_DAYS.seconds.toInt())
        val renewedCsrf = checkNotNull(result.cookie(CSRF_COOKIE))
        assertThat(renewedCsrf.value).isNotEqualTo(csrf.value)
        assertThat(renewedCsrf.maxAge).isNotZero()
        assertThat(renewedCsrf.isHttpOnly).isFalse()
        assertThat(renewedCsrf.secure).isTrue()
        assertThat(renewedCsrf.getAttribute("SameSite")).isEqualTo("Lax")
        assertThat(countSessions()).isEqualTo(1)
    }

    @Test
    fun logIn_withOtherCaseAndSurroundingSpacesInTheUsername_respondsNoContent() {
        // When
        val result = this.client.logIn(username = "  LESSONER ")

        // Then
        assertThat(result.response.status).isEqualTo(204)
    }

    @Test
    fun logIn_withIncompleteRequest_respondsBadRequestAndDoesNotCountTheAttempt() {
        // When
        val results =
            listOf(
                this.client.logIn(body = """{"password": "x"}"""),
                this.client.logIn(body = """{"username": "lessoner"}"""),
                this.client.logIn(body = """{"username": "", "password": "x"}"""),
                this.client.logIn(body = """{"username": "lessoner", "password": "${"p".repeat(73)}"}"""),
            )

        // Then
        results.forEach {
            assertThat(it.response.status).isEqualTo(400)
            assertThat(json(it)["code"].asText()).isEqualTo("VALIDATION_ERROR")
            assertThat(json(it)["errors"]).isNotEmpty()
        }
        assertThat(failedAttempts()).isNull()
    }

    @Test
    fun logIn_withASessionCookie_changesTheSessionId() {
        // Given
        val previous = this.client.newSession()

        // When
        val result = this.client.logIn(session = previous)

        // Then
        assertThat(result.response.status).isEqualTo(204)
        assertThat(checkNotNull(result.cookie(SESSION_COOKIE)).value).isNotEqualTo(previous.value)
        assertThat(
            this.client
                .me(previous)
                .response.status,
        ).isEqualTo(401)
    }

    @Test
    fun logIn_withWrongPasswordOrUnknownUser_respondsTheSameGenericUnauthorized() {
        // When
        val wrongPassword = this.client.logIn(password = "wrong")
        val unknownUser = this.client.logIn(username = "someone-else")

        // Then
        listOf(wrongPassword, unknownUser).forEach {
            assertThat(it.response.status).isEqualTo(401)
            assertThat(it.response.contentType).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
            assertThat(json(it)["code"].asText()).isEqualTo("INVALID_CREDENTIALS")
            assertThat(it.cookie(SESSION_COOKIE)).isNull()
        }
        assertThat(json(wrongPassword)["detail"]).isEqualTo(json(unknownUser)["detail"])
    }

    @Test
    fun logIn_withPasswordLongerThanBcryptLimitInBytes_respondsUnauthorized() {
        // When
        val result = this.client.logIn(password = "ñ".repeat(40))

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("INVALID_CREDENTIALS")
    }

    @Test
    fun logIn_fifthFailureInARow_locksTheUsernameForFifteenMinutes() {
        // Given
        repeat(4) {
            assertThat(
                this.client
                    .logIn(password = "wrong")
                    .response.status,
            ).isEqualTo(401)
        }

        // When
        val fifth = this.client.logIn(password = "wrong")

        // Then
        assertThat(fifth.response.status).isEqualTo(429)
        assertThat(json(fifth)["code"].asText()).isEqualTo("LOGIN_LOCKED")
        assertThat(json(fifth)["details"]["retryAfterSeconds"].asLong()).isEqualTo(900)
    }

    @Test
    fun logIn_withRightCredentialsWhileLocked_isRejectedWithoutSessionAndWithoutExtendingTheLock() {
        // Given
        lockUsername()
        val lockedUntil = lockedUntil()

        // When
        val result = this.client.logIn()

        // Then
        assertThat(result.response.status).isEqualTo(429)
        assertThat(json(result)["details"]["retryAfterSeconds"].asLong()).isBetween(1, 900)
        assertThat(result.cookie(SESSION_COOKIE)).isNull()
        assertThat(lockedUntil()).isEqualTo(lockedUntil)
    }

    @Test
    fun logIn_afterARightLogin_theFailureCounterStartsOver() {
        // Given
        repeat(4) { this.client.logIn(password = "wrong") }
        this.client.logIn()

        // When
        val result = this.client.logIn(password = "wrong")

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(failedAttempts()).isEqualTo(1)
    }

    @Test
    fun logIn_whenTheLockHasEnded_acceptsRightCredentials() {
        // Given
        lockUsername()
        expireLock()

        // When
        val result = this.client.logIn()

        // Then
        assertThat(result.response.status).isEqualTo(204)
    }

    @Test
    fun logIn_whenTheLockHasEnded_aFailureIsTheFirstOfANewSeries() {
        // Given
        lockUsername()
        expireLock()

        // When
        this.client.logIn(password = "wrong")

        // Then
        assertThat(failedAttempts()).isEqualTo(1)
    }

    @Test
    fun logIn_withManySimultaneousFailures_neverExceedsTheLimit() {
        // Given
        val csrf = this.client.newCsrfCookie()
        val executor = Executors.newFixedThreadPool(8)

        // When
        val results =
            try {
                executor
                    .invokeAll(List(8) { Callable { this.client.logIn(password = "wrong", csrf = csrf) } })
                    .map { it.get() }
            } finally {
                executor.shutdown()
            }

        // Then
        val statuses = results.map { it.response.status }
        assertThat(statuses.count { it == 401 }).isEqualTo(4)
        assertThat(statuses.count { it == 429 }).isEqualTo(4)
        assertThat(failedAttempts()).isEqualTo(5)
    }

    @Test
    fun anyRequestWithSession_renewsTheSessionCookieForThirtyDays() {
        // Given
        val session = this.client.newSession()

        // When
        val result = this.client.me(session)

        // Then
        assertThat(result.response.status).isEqualTo(204)
        val renewed = checkNotNull(result.cookie(SESSION_COOKIE))
        assertThat(renewed.value).isEqualTo(session.value)
        assertThat(renewed.maxAge).isEqualTo(THIRTY_DAYS.seconds.toInt())
    }

    @Test
    fun request_afterThirtyDaysWithoutUse_respondsSessionExpiredAndExpiresTheCookie() {
        // Given
        val session = this.client.newSession()
        val thirtyOneDaysAgo =
            Instant
                .now()
                .minus(THIRTY_DAYS)
                .minus(Duration.ofDays(1))
                .toEpochMilli()
        this.jdbcTemplate.update("update lessoner.spring_session set last_access_time = ?", thirtyOneDaysAgo)

        // When
        val result = this.client.me(session)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("SESSION_EXPIRED")
        assertThat(checkNotNull(result.cookie(SESSION_COOKIE)).maxAge).isZero()
        assertThat(
            this.client
                .me(null)
                .response.status,
        ).isEqualTo(401)
    }

    @Test
    fun logOut_withSession_closesItExpiresTheCookieAndRenewsTheCsrfCookie() {
        // Given
        val session = this.client.newSession()
        val csrf = this.client.newCsrfCookie()

        // When
        val result = this.client.logOut(session, csrf)

        // Then
        assertThat(result.response.status).isEqualTo(204)
        assertThat(checkNotNull(result.cookie(SESSION_COOKIE)).maxAge).isZero()
        val renewedCsrf = checkNotNull(result.cookie(CSRF_COOKIE))
        assertThat(renewedCsrf.value).isNotEqualTo(csrf.value)
        assertThat(renewedCsrf.maxAge).isNotZero()
        assertThat(
            this.client
                .me(session)
                .response.status,
        ).isEqualTo(401)
        assertThat(countSessions()).isZero()
    }

    @Test
    fun logOut_withoutSessionOrWithExpiredOne_respondsNoContentAndExpiresTheCookie() {
        // When
        val withoutSession = this.client.logOut(session = null)
        val withUnknownSession = this.client.logOut(session = Cookie(SESSION_COOKIE, "bm8tc2Vzc2lvbg=="))

        // Then
        listOf(withoutSession, withUnknownSession).forEach {
            assertThat(it.response.status).isEqualTo(204)
            assertThat(checkNotNull(it.cookie(SESSION_COOKIE)).maxAge).isZero()
        }
    }

    @Test
    fun logOut_closesOnlyTheSessionOfThatDevice() {
        // Given
        val phone = this.client.newSession()
        val laptop = this.client.newSession()

        // When
        this.client.logOut(phone)

        // Then
        assertThat(
            this.client
                .me(laptop)
                .response.status,
        ).isEqualTo(204)
        assertThat(
            this.client
                .me(phone)
                .response.status,
        ).isEqualTo(401)
    }

    @Test
    fun checkSession_withSession_respondsNoContentWithoutBody() {
        // Given
        val session = this.client.newSession()

        // When
        val result = this.client.me(session)

        // Then
        assertThat(result.response.status).isEqualTo(204)
        assertThat(result.response.contentAsString).isEmpty()
    }

    @Test
    fun checkSession_withoutSession_respondsUnauthenticatedAndSetsTheCsrfCookie() {
        // When
        val result = this.client.me(session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(result.response.contentType).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
        assertThat(result.cookie(CSRF_COOKIE)).isNotNull()
    }

    @Test
    fun checkSession_withASessionThatNoLongerExists_respondsSessionExpiredAndExpiresTheCookie() {
        // Given
        val session = this.client.newSession()
        this.jdbcTemplate.update("delete from lessoner.spring_session")

        // When
        val first = this.client.me(session)
        val second = this.client.me(null)

        // Then
        assertThat(first.response.status).isEqualTo(401)
        assertThat(json(first)["code"].asText()).isEqualTo("SESSION_EXPIRED")
        assertThat(checkNotNull(first.cookie(SESSION_COOKIE)).maxAge).isZero()
        assertThat(json(second)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun apiResource_withoutSession_respondsUnauthenticatedProblem() {
        // When
        val result = this.client.get("/api/entries", session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(result.response.contentType).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun apiResource_withASessionThatNoLongerExists_respondsSessionExpired() {
        // When
        val result = this.client.get("/api/entries", Cookie(SESSION_COOKIE, "bm8tc2Vzc2lvbg=="))

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("SESSION_EXPIRED")
    }

    @Test
    fun logIn_withoutCsrfHeader_respondsForbiddenAndDoesNotCountTheAttempt() {
        // Given
        val csrf = this.client.newCsrfCookie()

        // When
        val result =
            this.mockMvc
                .perform(
                    MockMvcRequestBuilders
                        .post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""{"username": "lessoner", "password": "wrong"}""")
                        .cookie(csrf),
                ).andReturn()

        // Then
        assertThat(result.response.status).isEqualTo(403)
        assertThat(json(result)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(failedAttempts()).isNull()
    }

    @Test
    fun logIn_withoutCsrfCookie_respondsForbiddenAndSetsOneThatMakesTheNextAttemptWork() {
        // When
        val first = this.client.logIn(csrf = null)
        val csrf = checkNotNull(first.cookie(CSRF_COOKIE))
        val second = this.client.logIn(csrf = csrf)

        // Then
        assertThat(first.response.status).isEqualTo(403)
        assertThat(json(first)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(second.response.status).isEqualTo(204)
    }

    @Test
    fun logOut_withoutCsrfToken_respondsForbidden() {
        // When
        val result = this.client.logOut(session = this.client.newSession(), csrf = null)

        // Then
        assertThat(result.response.status).isEqualTo(403)
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun countSessions(): Int? =
        this.jdbcTemplate.queryForObject("select count(*) from lessoner.spring_session", Int::class.java)

    private fun failedAttempts(): Int? =
        this.jdbcTemplate
            .queryForList(
                "select failed_attempts from lessoner.login_attempt where username = ?",
                Int::class.java,
                TestAuth.USERNAME,
            ).firstOrNull()

    private fun lockedUntil(): Instant? =
        this.jdbcTemplate
            .queryForObject(
                "select locked_until from lessoner.login_attempt where username = ?",
                Timestamp::class.java,
                TestAuth.USERNAME,
            )?.toInstant()

    private fun lockUsername() = repeat(5) { this.client.logIn(password = "wrong") }

    private fun expireLock() {
        this.jdbcTemplate.update(
            "update lessoner.login_attempt set locked_until = now() - interval '1 minute' where username = ?",
            TestAuth.USERNAME,
        )
    }

    private companion object {
        val THIRTY_DAYS: Duration = Duration.ofDays(30)
    }
}
