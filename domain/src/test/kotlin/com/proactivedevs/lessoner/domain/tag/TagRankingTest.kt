package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class TagRankingTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:15:30Z")

    private fun usage(
        name: String,
        entries: Long,
        id: TagId = TagId.new(),
    ) = TagUsage(Tag.restore(id, owner, TagName.of(name), TagColor.INDIGO, now), entries)

    private fun names(usages: List<TagUsage>) = TagRanking.byUsage(usages).map { it.tag.name.value }

    @Test
    fun givenDifferentUsage_whenByUsage_thenMostUsedFirst() {
        assertThat(names(listOf(usage("Gramática", 1), usage("Vocabulario", 5), usage("Ortografía", 3))))
            .containsExactly("Vocabulario", "Ortografía", "Gramática")
    }

    @Test
    fun givenSameUsage_whenByUsage_thenAlphabeticalIgnoringCaseAndAccents() {
        assertThat(names(listOf(usage("vocabulario", 2), usage("Árboles", 2), usage("Artículos", 2), usage("Zeta", 2))))
            .containsExactly("Árboles", "Artículos", "vocabulario", "Zeta")
    }

    @Test
    fun givenAllUnused_whenByUsage_thenAlphabetical() {
        assertThat(names(listOf(usage("Pronunciación", 0), usage("Artículos", 0), usage("Gramática", 0))))
            .containsExactly("Artículos", "Gramática", "Pronunciación")
    }

    @Test
    fun givenSameNameIgnoringAccentsAndSameUsage_whenByUsage_thenOrderedById() {
        val low = TagId(UUID.fromString("00000000-0000-0000-0000-000000000001"))
        val high = TagId(UUID.fromString("00000000-0000-0000-0000-000000000002"))

        val ranked = TagRanking.byUsage(listOf(usage("Arbol", 1, high), usage("Árbol", 1, low)))

        assertThat(ranked.map { it.tag.id }).containsExactly(low, high)
    }
}
