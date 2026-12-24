package com.proactivedevs.lessoner.users

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.input.commands.createuser.CreateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.createuser.CreateUserUseCase
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.cookie
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.user.User
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.collections.List

@IntegrationTest
class UsersIsolationIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var createUser: CreateUserUseCase

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var client: AuthClient
    private lateinit var ana: User
    private lateinit var luis: User

    @BeforeEach
    fun setUp() {
        this.client = AuthClient(this.mockMvc)
        this.ana = newUser("ana")
        this.luis = newUser("luis")
    }

    private fun newUser(name: String): User {
        val username = "$name-${UUID.randomUUID()}"
        this.createUser.execute(CreateUserCommand(username, PASSWORD))
        return checkNotNull(this.userRepository.find(Username.of(username)))
    }

    private fun session(user: User) =
        checkNotNull(this.client.logIn(user.username.value, PASSWORD).cookie(AuthClient.SESSION_COOKIE))

    private fun entry(user: User): UUID {
        val entry =
            Entry.register(
                user.ownerId,
                EntryText.of("Yesterday I have gone to the market."),
                EntryText.of("Yesterday I went to the market."),
                Explanation.of("Past simple with yesterday"),
                emptySet(),
                null,
                Instant.now().minus(Duration.ofDays(10)),
                type = EntryType.ERROR,
            )
        this.transactionTemplate.executeWithoutResult {
            this.entryRepository.insertIfAbsent(
                entry,
                IdempotencyKey(UUID.randomUUID()),
                RequestFingerprint.of(entry.id.value.toString()),
            )
        }
        return entry.id.value
    }

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsByteArray)

    private fun created(result: MvcResult): String {
        assertThat(result.response.status).isEqualTo(201)
        return json(result)["id"].asText()
    }

    private fun outcome(result: MvcResult): List<Any?> {
        val body =
            result.response.contentAsString
                .takeIf { it.isNotEmpty() }
                ?.let(this.objectMapper::readTree)
        return listOf(result.response.status, body?.get("code")?.asText(), body?.get("detail")?.asText())
    }

    private fun views(
        session: Cookie,
        paths: List<String>,
    ): List<Pair<Int, JsonNode>> =
        paths.map {
            val result = this.client.get(it, session)
            result.response.status to json(result)
        }

    @Test
    fun aUser_neitherSeesNorChangesAnythingOfAnother() {
        val anaSession = session(this.ana)
        val luisSession = session(this.luis)
        val luisBefore = views(luisSession, LISTINGS)
        assertThat(luisBefore.map { it.first }).containsOnly(200)

        val entryId = entry(this.ana)
        val tagId = created(this.client.post("/api/tags", anaSession, """{"name": "Phrases"}"""))
        val classId = created(this.client.post("/api/class-sessions", anaSession, "{}"))
        val test = this.client.post("/api/practice/tests", anaSession, TIME_ZONE)
        val testId = created(test)
        val questionId = json(test)["currentQuestion"]["id"].asText()
        val anaPaths =
            LISTINGS +
                listOf(
                    "/api/entries/$entryId",
                    "/api/class-sessions/$classId/entries",
                    "/api/class-sessions/$classId/summary",
                    "/api/practice/tests/$testId",
                )
        val anaBefore = views(anaSession, anaPaths)
        assertThat(anaBefore.map { it.first }).containsOnly(200)

        assertThat(views(luisSession, LISTINGS)).isEqualTo(luisBefore)

        val attempts: List<(String, String, String, String) -> MvcResult> =
            listOf(
                { entry, _, _, _ -> this.client.get("/api/entries/$entry", luisSession) },
                { entry, _, _, _ ->
                    this.client.patch("/api/entries/$entry", luisSession, """{"explanation": "Mine"}""")
                },
                { entry, _, _, _ -> this.client.delete("/api/entries/$entry", luisSession) },
                { entry, _, _, _ -> this.client.post("/api/entries/$entry/restore", luisSession, "") },
                { _, tag, _, _ -> this.client.patch("/api/tags/$tag", luisSession, """{"name": "Mine"}""") },
                { _, tag, _, _ -> this.client.delete("/api/tags/$tag", luisSession) },
                { _, _, clazz, _ -> this.client.patch("/api/class-sessions/$clazz", luisSession, "{}") },
                { _, _, clazz, _ -> this.client.post("/api/class-sessions/$clazz/finish", luisSession, "") },
                { _, _, clazz, _ -> this.client.get("/api/class-sessions/$clazz/entries", luisSession) },
                { _, _, clazz, _ -> this.client.get("/api/class-sessions/$clazz/summary", luisSession) },
                { _, _, _, practice -> this.client.get("/api/practice/tests/$practice", luisSession) },
                { _, _, _, practice -> this.client.get("/api/practice/tests/$practice/result", luisSession) },
                { _, _, _, practice -> this.client.post("/api/practice/tests/$practice/abandon", luisSession, "") },
                { _, _, _, practice ->
                    this.client.post(
                        "/api/practice/tests/$practice/questions/$questionId/answers",
                        luisSession,
                        """{"step": "CHOOSE", "response": ["a"], "elapsedMs": 1}""",
                    )
                },
                { _, tag, _, _ -> register(luisSession, ""","tagIds": ["$tag"]""") },
                { _, _, clazz, _ -> register(luisSession, ""","classSession": {"id": "$clazz"}""") },
            )
        val unknown = UUID.randomUUID().toString()
        attempts.forEach { attempt ->
            val onAnother = outcome(attempt(entryId.toString(), tagId, classId, testId))
            assertThat(onAnother).isEqualTo(outcome(attempt(unknown, unknown, unknown, unknown)))
            assertThat(onAnother.first()).isEqualTo(404)
        }

        assertThat(views(anaSession, anaPaths)).isEqualTo(anaBefore)
        assertThat(views(luisSession, LISTINGS)).isEqualTo(luisBefore)
    }

    @Test
    fun eachUser_hasItsOwnActiveClassPracticeTestAndTagNames() {
        val anaSession = session(this.ana)
        val luisSession = session(this.luis)
        entry(this.ana)
        entry(this.luis)

        listOf(anaSession, luisSession).forEach {
            created(this.client.post("/api/tags", it, """{"name": "Phrases"}"""))
            created(this.client.post("/api/class-sessions", it, "{}"))
            created(this.client.post("/api/practice/tests", it, TIME_ZONE))
        }

        val anaClass = json(this.client.get("/api/class-sessions/active", anaSession))
        val luisClass = json(this.client.get("/api/class-sessions/active", luisSession))
        assertThat(anaClass["id"]).isNotEqualTo(luisClass["id"])
    }

    private fun register(
        session: Cookie,
        extra: String,
    ): MvcResult =
        this.client.post(
            "/api/entries",
            session,
            """{"originalText": "I has", "correctedText": "I have"$extra}""",
            mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
        )

    private companion object {
        const val PASSWORD = "secret-password"
        const val TIME_ZONE = """{"timeZone": "Europe/Madrid"}"""
        private const val PERIOD =
            "from=2026-01-01&to=2027-12-31&compareFrom=2024-01-01&compareTo=2025-12-31&timeZone=Europe/Madrid"

        val LISTINGS =
            listOf(
                "/api/entries",
                "/api/entries/pending/count",
                "/api/tags",
                "/api/tags/deleted",
                "/api/class-sessions?timeZone=Europe/Madrid",
                "/api/metrics/summary?$PERIOD",
                "/api/metrics/errors-by-tag?$PERIOD",
                "/api/metrics/evolution?from=2026-01-01&to=2027-12-31&granularity=MONTH&timeZone=Europe/Madrid",
                "/api/practice/summary?timeZone=Europe/Madrid",
                "/api/practice/progress",
                "/api/practice/entries?filter=STRUGGLING",
                "/api/practice/entries?filter=MASTERED",
                "/api/practice/tests?timeZone=Europe/Madrid",
            )
    }
}
