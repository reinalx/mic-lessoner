package com.proactivedevs.lessoner.users

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.util.UUID

@IntegrationTest
class UsersIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var commandLine: UsersCommandLine

    private lateinit var client: AuthClient

    private val ana = "ana-${UUID.randomUUID()}"
    private val luis = "luis-${UUID.randomUUID()}"
    private val out = ByteArrayOutputStream()
    private val err = ByteArrayOutputStream()

    @BeforeEach
    fun setUp() {
        this.client = AuthClient(this.mockMvc)
    }

    private fun run(
        command: UsersCommand,
        password: String = PASSWORD,
    ): Int =
        this.commandLine.run(
            command,
            PasswordPrompt(null) { password },
            PrintStream(this.out, true),
            PrintStream(this.err, true),
        )

    private fun logIn(
        username: String,
        password: String = PASSWORD,
    ): MvcResult = this.client.logIn(username, password)

    private fun session(
        username: String,
        password: String = PASSWORD,
    ) = checkNotNull(logIn(username, password).cookie(AuthClient.SESSION_COOKIE))

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsByteArray)

    private fun assertProblem(
        result: MvcResult,
        code: String,
    ) {
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo(code)
    }

    private fun status(result: MvcResult) = result.response.status

    @Test
    fun add_createsAUserThatCanLogInAtOnceWithItsCatalogAndNothingElse() {
        assertThat(run(UsersCommand.Add("  ${this.ana.uppercase()} "))).isZero()

        val session = session(this.ana)
        assertThat(json(this.client.get("/api/tags", session))).hasSize(12)
        assertThat(json(this.client.get("/api/entries", session))["items"]).isEmpty()
        assertThat(json(this.client.get("/api/class-sessions?timeZone=Europe/Madrid", session))["items"]).isEmpty()
        assertThat(this.out.toString() + this.err.toString()).doesNotContain(PASSWORD)
    }

    @Test
    fun add_withANameInUse_failsAndKeepsTheFirstPassword() {
        run(UsersCommand.Add(this.ana))

        assertThat(run(UsersCommand.Add(this.ana.uppercase()), "another-password")).isEqualTo(1)

        assertThat(this.err.toString()).contains("Ya existe")
        assertThat(status(logIn(this.ana))).isEqualTo(204)
    }

    @Test
    fun add_withAShortPassword_createsNothing() {
        assertThat(run(UsersCommand.Add(this.ana), "1234567")).isEqualTo(1)

        assertThat(run(UsersCommand.Deactivate(this.ana))).isEqualTo(1)
    }

    @Test
    fun add_afterAnotherUserChangedItsTags_givesTheOriginalCatalog() {
        run(UsersCommand.Add(this.ana))
        val anaSession = session(this.ana)
        val removed = json(this.client.get("/api/tags", anaSession))[0]["id"].asText()
        this.client.delete("/api/tags/$removed", anaSession)

        run(UsersCommand.Add(this.luis))

        assertThat(json(this.client.get("/api/tags", session(this.luis)))).hasSize(12)
        assertThat(json(this.client.get("/api/tags", anaSession))).hasSize(11)
    }

    @Test
    fun setPassword_closesOnlyTheSessionsOfThatUser() {
        run(UsersCommand.Add(this.ana))
        run(UsersCommand.Add(this.luis))
        val phone = session(this.ana)
        val laptop = session(this.ana)
        val other = session(this.luis)

        assertThat(run(UsersCommand.SetPassword(this.ana), "new-password")).isZero()

        assertProblem(this.client.me(phone), "SESSION_EXPIRED")
        assertProblem(this.client.me(laptop), "SESSION_EXPIRED")
        assertThat(status(this.client.me(other))).isEqualTo(204)
        assertProblem(logIn(this.ana), "INVALID_CREDENTIALS")
        assertThat(status(logIn(this.ana, "new-password"))).isEqualTo(204)
    }

    @Test
    fun setPassword_unlocksABlockedUser() {
        run(UsersCommand.Add(this.ana))
        repeat(5) { logIn(this.ana, "wrong-password") }
        assertThat(status(logIn(this.ana))).isEqualTo(429)

        run(UsersCommand.SetPassword(this.ana), "new-password")

        assertThat(status(logIn(this.ana, "new-password"))).isEqualTo(204)
    }

    @Test
    fun deactivateAndReactivate_closeTheSessionsAndKeepTheRecords() {
        run(UsersCommand.Add(this.ana))
        run(UsersCommand.Add(this.luis))
        val session = session(this.ana)
        val other = session(this.luis)
        this.client.post("/api/tags", session, """{"name": "Mine"}""")

        assertThat(run(UsersCommand.Deactivate(this.ana))).isZero()
        assertThat(run(UsersCommand.Deactivate(this.ana))).isZero()

        assertProblem(this.client.me(session), "SESSION_EXPIRED")
        assertThat(status(this.client.me(other))).isEqualTo(204)
        val rejected = logIn(this.ana)
        assertProblem(rejected, "INVALID_CREDENTIALS")
        assertThat(json(rejected)).isEqualTo(json(logIn(this.luis, "wrong-password")))

        assertThat(run(UsersCommand.Reactivate(this.ana))).isZero()
        assertThat(run(UsersCommand.Reactivate(this.ana))).isZero()
        assertThat(json(this.client.get("/api/tags", session(this.ana)))).hasSize(13)
    }

    @Test
    fun list_showsEveryUserSortedWithItsStatusAndNoSecrets() {
        run(UsersCommand.Add(this.luis))
        run(UsersCommand.Add(this.ana))
        run(UsersCommand.Deactivate(this.ana))
        this.out.reset()

        assertThat(run(UsersCommand.ListAll)).isZero()

        val mine =
            this.out
                .toString()
                .lines()
                .filter { it.startsWith(this.ana) || it.startsWith(this.luis) }
        assertThat(mine).hasSize(2)
        assertThat(mine[0]).matches("$ana\tdesactivado\t\\d{4}-\\d{2}-\\d{2}")
        assertThat(mine[1]).matches("$luis\tactivo\t\\d{4}-\\d{2}-\\d{2}")
        assertThat(this.out.toString()).doesNotContain("\$2", PASSWORD)
    }

    @Test
    fun deactivate_anUnknownUser_exitsWithOne() {
        assertThat(run(UsersCommand.Deactivate(this.ana))).isEqualTo(1)

        assertThat(this.err.toString()).contains("No existe")
    }

    private companion object {
        const val PASSWORD = "secret-password"
    }
}
