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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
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
    fun logInWithoutEntries() {
        this.jdbcTemplate.update("delete from lessoner.entry where owner_id = ?::uuid", TestAuth.OWNER_ID)
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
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

    private fun registerEntryWith(vararg tagNames: String) {
        val tagIds = tagNames.joinToString(",") { "\"${idOf(it)}\"" }
        val result =
            this.client.post(
                "/api/entries",
                this.session,
                """{"originalText": "I have 30 years", "correctedText": "I am 30 years old", "tagIds": [$tagIds]}""",
                mapOf("Idempotency-Key" to UUID.randomUUID().toString()),
            )
        assertThat(result.response.status).isEqualTo(201)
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
        this.seedInitialTagCatalogUseCase.execute(SeedInitialTagCatalogCommand(UUID.fromString(TestAuth.OWNER_ID)))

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
}
