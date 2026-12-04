package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class InitialTagCatalogTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:15:30.123456789Z")

    private val tags = InitialTagCatalog.tagsFor(owner, now)

    @Test
    fun givenOwner_whenTagsFor_thenTwelveTagsWithTheNamesOfTheCriterion() {
        assertThat(tags.map { it.name.value })
            .containsExactly(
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
    fun givenOwnerAndNow_whenTagsFor_thenTagsBelongToTheOwnerWithTheNowTruncated() {
        val expected = Instant.parse("2026-10-14T10:15:30.123456Z")

        assertThat(tags).allSatisfy {
            assertThat(it.ownerId).isEqualTo(owner)
            assertThat(it.createdAt).isEqualTo(expected)
        }
        assertThat(tags.map { it.id }).doesNotHaveDuplicates()
    }
}
