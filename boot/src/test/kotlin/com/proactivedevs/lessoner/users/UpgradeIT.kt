package com.proactivedevs.lessoner.users

import com.proactivedevs.lessoner.MainApplication
import com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser.ConfiguredUserImportException
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.config.cookie
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.test.web.servlet.MockMvc
import org.testcontainers.containers.PostgreSQLContainer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64
import java.util.UUID
import kotlin.collections.Map

/** Starts whole applications against their own databases, as an installation being updated would. */
@IntegrationTest
@ExtendWith(OutputCaptureExtension::class)
class UpgradeIT {
    @Autowired
    private lateinit var container: PostgreSQLContainer<*>

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var mockMvc: MockMvc

    private val http = HttpClient.newHttpClient()

    private fun newDatabase(name: String): String {
        this.jdbcTemplate.execute("drop database if exists $name with (force)")
        this.jdbcTemplate.execute("create database $name")
        return this.container.jdbcUrl.replace("/${this.container.databaseName}", "/$name")
    }

    private fun query(url: String) =
        JdbcTemplate(DriverManagerDataSource(url, this.container.username, this.container.password))

    private fun previousVersion(url: String) {
        Flyway
            .configure()
            .dataSource(url, this.container.username, this.container.password)
            .schemas("lessoner")
            .defaultSchema("lessoner")
            .target(LAST_PREVIOUS_MIGRATION)
            .load()
            .migrate()
    }

    private fun records(database: JdbcTemplate) {
        val owner = UUID.fromString(TestAuth.OWNER_ID)
        database.update("insert into lessoner.tag_catalog_seed (owner_id, seeded_at) values (?, now())", owner)
        database.update(
            "insert into lessoner.entry (id, owner_id, type, original_text, corrected_text, occurred_at, " +
                "created_at, updated_at, idempotency_key, request_fingerprint) " +
                "values (?, ?, 'ERROR', 'I has', 'I have', now(), now(), now(), ?, repeat('a', 64))",
            UUID.randomUUID(),
            owner,
            UUID.randomUUID(),
        )
    }

    // A session opened through the running application, moved as it is to the other database.
    private fun openSession(database: JdbcTemplate): String {
        val cookie = AuthClient(this.mockMvc).newSession()
        val id = String(Base64.getDecoder().decode(cookie.value))
        val session =
            this.jdbcTemplate.queryForMap("select * from lessoner.spring_session where session_id = ?", id)
        insert(database, "lessoner.spring_session", session)
        this.jdbcTemplate
            .queryForList(
                "select * from lessoner.spring_session_attributes where session_primary_id = ?",
                session["primary_id"],
            ).forEach { insert(database, "lessoner.spring_session_attributes", it) }
        return cookie.value
    }

    private fun insert(
        database: JdbcTemplate,
        table: String,
        row: Map<String, Any?>,
    ) {
        database.update(
            "insert into $table (${row.keys.joinToString()}) values (${row.keys.joinToString { "?" }})",
            *row.values.toTypedArray(),
        )
    }

    private fun start(
        url: String,
        username: String = TestAuth.USERNAME,
        passwordHash: String = TestAuth.PASSWORD_HASH,
        ownerId: String = TestAuth.OWNER_ID,
    ): ConfigurableApplicationContext =
        SpringApplicationBuilder(MainApplication::class.java)
            .run(
                "--server.port=0",
                "--spring.datasource.url=$url&currentSchema=lessoner",
                "--spring.datasource.username=${this.container.username}",
                "--spring.datasource.password=${this.container.password}",
                "--lessoner.auth.username=$username",
                "--lessoner.auth.password-hash=$passwordHash",
                "--lessoner.auth.owner-id=$ownerId",
            )

    private fun runCommand(
        url: String,
        args: List<String>,
        authentication: Map<String, String> = emptyMap(),
    ): Int {
        val properties =
            authentication +
                mapOf(
                    "spring.datasource.url" to "$url&currentSchema=lessoner",
                    "spring.datasource.username" to this.container.username,
                    "spring.datasource.password" to this.container.password,
                )
        properties.forEach(System::setProperty)
        try {
            return UsersCommandMode.run(args)
        } finally {
            properties.keys.forEach(System::clearProperty)
        }
    }

    private fun usernames(url: String) =
        query(url).queryForList("select username from lessoner.app_user", String::class.java)

    private fun ConfigurableApplicationContext.request(
        path: String,
        cookies: String = "",
        body: String? = null,
        csrf: String = "",
    ): HttpResponse<String> {
        val port = environment.getProperty("local.server.port")
        val request = HttpRequest.newBuilder(URI("http://localhost:$port$path")).header("Cookie", cookies)
        body?.let {
            request
                .header("Content-Type", "application/json")
                .header(AuthClient.CSRF_HEADER, csrf)
                .POST(HttpRequest.BodyPublishers.ofString(it))
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun ConfigurableApplicationContext.logIn(
        username: String = TestAuth.USERNAME,
        password: String = TestAuth.PASSWORD,
    ): HttpResponse<String> {
        val csrf = "token"
        return request(
            "/api/auth/login",
            "${AuthClient.CSRF_COOKIE}=$csrf",
            """{"username": "$username", "password": "$password"}""",
            csrf,
        )
    }

    @Test
    fun update_keepsRecordsTagsAndOpenSessions(output: CapturedOutput) {
        val url = newDatabase("upgrade")
        previousVersion(url)
        val database = query(url)
        records(database)
        val session = openSession(database)

        start(url).use { application ->
            val cookies = "${AuthClient.SESSION_COOKIE}=$session"
            assertThat(application.request("/api/auth/me", cookies).statusCode()).isEqualTo(204)
            assertThat(application.request("/api/entries", cookies).body()).contains("I have")
            assertThat(application.logIn().statusCode()).isEqualTo(204)
        }
        start(url, passwordHash = OTHER_HASH).use { application ->
            assertThat(application.logIn().statusCode()).isEqualTo(204)
        }
        assertThat(output).contains("LESSONER_AUTH_* variables are no longer used")

        assertThat(database.queryForList("select owner_id from lessoner.app_user", UUID::class.java))
            .containsExactly(UUID.fromString(TestAuth.OWNER_ID))
        assertThat(database.queryForObject("select count(*) from lessoner.tag_catalog_seed", Int::class.java))
            .isEqualTo(1)
    }

    @Test
    fun update_withoutTheVariables_refusesToStartSoThatRecordsKeepTheirOwner() {
        val url = newDatabase("orphaned")
        previousVersion(url)
        records(query(url))

        assertThatThrownBy { start(url, "", "", "") }
            .isInstanceOf(ConfiguredUserImportException.OrphanedRecords::class.java)
    }

    @Test
    fun usersCommand_withRecordsButNoUsers_failsWithoutCreatingTheUser() {
        val url = newDatabase("orphaned_command")
        previousVersion(url)
        records(query(url))

        assertThat(runCommand(url, listOf("add", "ana"))).isEqualTo(1)

        assertThat(usernames(url)).isEmpty()
    }

    @Test
    fun usersCommand_startsWithoutAWebServerAndImportsTheConfiguredUserFirst() {
        val url = newDatabase("command")

        val exitCode =
            runCommand(
                url,
                listOf("deactivate", "nobody"),
                mapOf(
                    "lessoner.auth.username" to TestAuth.USERNAME,
                    "lessoner.auth.password-hash" to TestAuth.PASSWORD_HASH,
                    "lessoner.auth.owner-id" to TestAuth.OWNER_ID,
                ),
            )

        assertThat(exitCode).isEqualTo(1)
        assertThat(usernames(url)).containsExactly(TestAuth.USERNAME)
    }

    @Test
    fun start_withOnlySomeVariables_failsNamingTheMissingOnes() {
        val url = newDatabase("incomplete")

        assertThatThrownBy { start(url, passwordHash = "", ownerId = "") }
            .hasMessage("Missing or invalid: LESSONER_AUTH_PASSWORD_HASH, LESSONER_AUTH_OWNER_ID")
    }

    @Test
    fun start_onAnEmptyDatabaseWithoutVariables_runsWithoutUsers(output: CapturedOutput) {
        start(newDatabase("fresh"), "", "", "").use { application ->
            assertThat(application.request("/actuator/health").statusCode()).isEqualTo(200)
            val rejected = application.logIn()
            assertThat(rejected.statusCode()).isEqualTo(401)
            assertThat(rejected.body()).contains("INVALID_CREDENTIALS")
        }
        assertThat(output).contains("There are no users yet")
    }

    private companion object {
        const val LAST_PREVIOUS_MIGRATION = "202612231000"
        val OTHER_HASH = "\$2a\$04\$" + "a".repeat(53)
    }
}
