package com.proactivedevs.lessoner.tags

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogCommand
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogUseCase
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.util.UUID

@IntegrationTest
class TagsIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var seedInitialTagCatalogUseCase: SeedInitialTagCatalogUseCase

    private lateinit var client: AuthClient
    private lateinit var session: Cookie

    @BeforeEach
    fun logInWithTheInitialCatalog() {
        restoreInitialCatalog()
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    @AfterEach
    fun restoreInitialCatalog() {
        listOf("entry", "class_session", "tag", "tag_catalog_seed").forEach {
            this.jdbcTemplate.update("delete from lessoner.$it where owner_id = ?::uuid", TestAuth.OWNER_ID)
        }
        seed()
    }

    private fun seed() =
        this.seedInitialTagCatalogUseCase.execute(SeedInitialTagCatalogCommand(UUID.fromString(TestAuth.OWNER_ID)))

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun create(name: String) = this.client.post("/api/tags", this.session, """{"name": "$name"}""")

    private fun rename(
        id: String,
        name: String,
    ) = this.client.patch("/api/tags/$id", this.session, """{"name": "$name"}""")

    private fun delete(id: String) = this.client.delete("/api/tags/$id", this.session)

    private fun entries(query: String = "") = json(this.client.get("/api/entries$query", this.session))["items"]

    private fun assertError(
        result: MvcResult,
        status: Int,
        code: String,
    ): JsonNode {
        assertThat(result.response.status).isEqualTo(status)
        return json(result).also { assertThat(it["code"].asText()).isEqualTo(code) }
    }

    private fun listTags(): List<JsonNode> =
        this.objectMapper
            .readTree(
                this.client
                    .get("/api/tags", this.session)
                    .response.contentAsString,
            ).toList()

    private fun names() = listTags().map { it["name"].asText() }

    private fun idOf(name: String) = listTags().first { it["name"].asText() == name }["id"].asText()

    private fun registerEntryWith(vararg tagNames: String): String {
        val tagIds = tagNames.joinToString(",") { "\"${idOf(it)}\"" }
        val result =
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "I have 30 years", "correctedText": "I am 30 years old", "tagIds": [$tagIds]}""",
                mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )
        assertThat(result.response.status).isEqualTo(201)
        return json(result)["id"].asText()
    }

    @Test
    fun listTags_atFirstUse_returnsTheTwelveTagsOfTheCatalog() {
        // When
        val result = this.client.get("/api/tags", this.session)

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(names()).containsExactlyInAnyOrder(
            "Gramática",
            "Tiempos verbales",
            "Preposiciones",
            "Artículos",
            "Orden de palabras",
            "Vocabulario",
            "Traducción literal",
            "False friends",
            "Collocations",
            "Phrasal verbs",
            "Pronunciación",
            "Ortografía",
        )
    }

    @Test
    fun listTags_atFirstUse_hasTheColorsOfTheCatalogAndNoneRepeated() {
        // When
        val colors = listTags().associate { it["name"].asText() to it["color"].asText() }

        // Then
        assertThat(colors)
            .containsEntry("Gramática", "INDIGO")
            .containsEntry("Preposiciones", "ORANGE")
            .containsEntry("Ortografía", "SLATE")
        assertThat(colors.values).doesNotHaveDuplicates()
    }

    @Test
    fun seedingAgain_keepsASingleTagPerCatalogName() {
        // When
        seed()

        // Then
        assertThat(listTags()).hasSize(12)
    }

    @Test
    fun listTags_withoutEntries_isAlphabetical() {
        assertThat(names()).containsExactly(
            "Artículos",
            "Collocations",
            "False friends",
            "Gramática",
            "Orden de palabras",
            "Ortografía",
            "Phrasal verbs",
            "Preposiciones",
            "Pronunciación",
            "Tiempos verbales",
            "Traducción literal",
            "Vocabulario",
        )
    }

    @Test
    fun listTags_withUsedTags_startsWithTheMostUsedAndThenAlphabetical() {
        // Given
        repeat(3) { registerEntryWith("Preposiciones") }
        registerEntryWith("Gramática")
        registerEntryWith("Preposiciones", "Gramática")

        // When
        val names = names()

        // Then
        assertThat(names.take(2)).containsExactly("Preposiciones", "Gramática")
        assertThat(names.drop(2)).isSorted()
    }

    @Test
    fun listTags_afterUsingAnotherTagMore_changesTheOrderButNotTheColors() {
        // Given
        repeat(3) { registerEntryWith("Preposiciones") }
        val colorsBefore = listTags().associate { it["name"].asText() to it["color"].asText() }

        // When
        repeat(5) { registerEntryWith("Vocabulario") }

        // Then
        assertThat(names().first()).isEqualTo("Vocabulario")
        assertThat(listTags().associate { it["name"].asText() to it["color"].asText() }).isEqualTo(colorsBefore)
    }

    @Test
    fun listTags_withTagOfOtherOwner_doesNotIncludeIt() {
        // Given
        this.jdbcTemplate.update(
            "insert into lessoner.tag (id, owner_id, name, color, created_at) values (?, ?, 'Ajena', 'RED', now())",
            UUID.randomUUID(),
            UUID.randomUUID(),
        )

        // When / Then
        assertThat(names()).doesNotContain("Ajena").hasSize(12)
    }

    @Test
    fun listTags_withoutSession_respondsUnauthorized() {
        // When
        val result = this.client.get("/api/tags", null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(this.objectMapper.readTree(result.response.contentAsString)["code"].asText())
            .isEqualTo("UNAUTHENTICATED")
    }

    @Test
    fun createTag_withNewName_respondsCreatedAndListsIt() {
        val result = create("  Inglés   de oficina ")

        assertThat(result.response.status).isEqualTo(201)
        val created = json(result)
        assertThat(created["name"].asText()).isEqualTo("Inglés de oficina")
        assertThat(created["color"].asText()).isEqualTo("SLATE")
        assertThat(created["entryCount"].asLong()).isZero()
        assertThat(names()).contains("Inglés de oficina")
    }

    @Test
    fun createTag_withNameInUse_respondsConflictWithTheExistingOne() {
        val body = assertError(create("gramatica"), 409, "TAG_NAME_IN_USE")

        assertThat(body["details"]["tagId"].asText()).isEqualTo(idOf("Gramática"))
        assertThat(body["details"]["name"].asText()).isEqualTo("Gramática")
        assertThat(names()).hasSize(12)
    }

    @Test
    fun createTag_withBlankName_respondsValidationError() {
        val body = assertError(create("   "), 400, "VALIDATION_ERROR")

        assertThat(body["errors"][0]["field"].asText()).isEqualTo("name")
    }

    @Test
    fun createTag_withoutCsrf_respondsForbidden() {
        val result = this.client.post("/api/tags", this.session, """{"name": "Modismos"}""", csrf = null)

        assertError(result, 403, "ACCESS_DENIED")
    }

    @Test
    fun createTag_withNameOfADeletedOne_recoversItWithItsEntries() {
        val id = idOf("Pronunciación")
        registerEntryWith("Pronunciación")
        delete(id)

        val deleted = json(this.client.get("/api/tags/deleted", this.session))
        assertThat(deleted.map { it["name"].asText() }).containsExactly("Pronunciación")
        assertThat(deleted[0]["entryCount"].asLong()).isEqualTo(1)
        assertThat(entries("?tagId=$id")).isEmpty()

        val result = create("pronunciacion")

        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["id"].asText()).isEqualTo(id)
        assertThat(json(result)["name"].asText()).isEqualTo("Pronunciación")
        assertThat(json(result)["entryCount"].asLong()).isEqualTo(1)
        assertThat(names()).contains("Pronunciación")
        assertThat(entries("?tagId=$id")).hasSize(1)
        assertThat(json(this.client.get("/api/tags/deleted", this.session))).isEmpty()
    }

    @Test
    fun renameTag_ofTheCatalog_isSeenInItsEntries() {
        registerEntryWith("Artículos")

        val result = rename(idOf("Artículos"), "Articles")

        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["entryCount"].asLong()).isEqualTo(1)
        assertThat(json(result)["color"].asText()).isEqualTo("LIME")
        assertThat(entries()[0]["tags"][0]["name"].asText()).isEqualTo("Articles")
    }

    @Test
    fun renameTag_changingOnlyCaseOrAccents_isAllowed() {
        val result = rename(idOf("Gramática"), "GRAMATICA")

        assertThat(result.response.status).isEqualTo(200)
        assertThat(names()).contains("GRAMATICA")
    }

    @Test
    fun renameTag_toTheNameOfAnotherOne_respondsConflict() {
        val articles = idOf("Artículos")
        delete(idOf("Pronunciación"))

        assertError(rename(articles, "GRAMATICA"), 409, "TAG_NAME_IN_USE")
        val body = assertError(rename(articles, "pronunciacion"), 409, "TAG_NAME_DELETED")

        assertThat(body["details"]["name"].asText()).isEqualTo("Pronunciación")
        assertThat(names()).contains("Artículos")
    }

    @Test
    fun deleteTag_keepsItInItsEntriesAndIsIdempotent() {
        val id = idOf("Artículos")
        val entryId = registerEntryWith("Artículos")
        val before = json(this.client.get("/api/entries/$entryId", this.session))

        assertThat(delete(id).response.status).isEqualTo(204)
        assertThat(delete(id).response.status).isEqualTo(204)

        val after = json(this.client.get("/api/entries/$entryId", this.session))
        assertThat(after["tags"]).isEqualTo(before["tags"])
        assertThat(after["pending"]).isEqualTo(before["pending"])
        assertThat(names()).doesNotContain("Artículos")
        assertError(rename(id, "Articles"), 404, "TAG_NOT_FOUND")
        seed()
        assertThat(names()).doesNotContain("Artículos")
    }

    @Test
    fun tagOfAnotherOwner_cannotBeRenamedNorDeleted() {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.tag (id, owner_id, name, color, created_at) values (?, ?, 'De otro', 'RED', now())",
            id,
            UUID.randomUUID(),
        )

        assertError(rename(id.toString(), "Mía"), 404, "TAG_NOT_FOUND")
        assertError(delete(id.toString()), 404, "TAG_NOT_FOUND")
        assertThat(
            this.jdbcTemplate.queryForObject(
                "select count(*) from lessoner.tag where id = ? and name = 'De otro' and deleted_at is null",
                Long::class.java,
                id,
            ),
        ).isEqualTo(1)
    }

    @Test
    fun deletedTag_canBeKeptOrRemovedByItsEntryButNotAdded() {
        val articles = idOf("Artículos")
        val grammar = idOf("Gramática")
        val tagged = registerEntryWith("Artículos")
        val other = registerEntryWith("Gramática")
        delete(articles)

        fun edit(
            entryId: String,
            vararg tagIds: String,
        ) = this.client.patch(
            "/api/entries/$entryId",
            this.session,
            """{"tagIds": [${tagIds.joinToString { "\"$it\"" }}]}""",
        )

        assertThat(edit(tagged, articles, grammar).response.status).isEqualTo(200)
        assertError(edit(other, articles), 404, "TAG_NOT_FOUND")
        assertThat(edit(tagged, grammar).response.status).isEqualTo(200)
        assertError(edit(tagged, articles), 404, "TAG_NOT_FOUND")
        val register =
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "a", "correctedText": "b", "tagIds": ["$articles"]}""",
                mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )
        assertError(register, 404, "TAG_NOT_FOUND")
    }

    @Test
    fun deletedTag_doesNotCountInTheTopTagsOfAClass() {
        val session = json(this.client.post("/api/class-sessions", this.session, "{}"))["id"].asText()
        registerEntryWith("Artículos")
        registerEntryWith("Artículos", "Gramática")
        delete(idOf("Artículos"))

        val summary = json(this.client.get("/api/class-sessions/$session/summary", this.session))

        assertThat(summary["topTags"]).hasSize(1)
        assertThat(summary["topTags"][0]["count"].asLong()).isEqualTo(1)
    }
}
