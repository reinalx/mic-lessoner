package com.proactivedevs.lessoner.domain.metrics

import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.tuple
import org.instancio.Instancio
import org.instancio.Select.field
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class ErrorsByTagTest {
    private val period = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
    private val comparisonPeriod = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10))

    private data class Counts(
        val name: String?,
        val errors: Int,
        val previousErrors: Int,
        val deleted: Boolean = false,
    )

    private fun tag(
        name: String,
        deleted: Boolean = false,
    ): Tag =
        Instancio
            .of(Tag::class.java)
            .set(field(Tag::class.java, "name"), TagName.of(name))
            .set(field(Tag::class.java, "deletedAt"), Instant.parse("2026-12-01T00:00:00Z").takeIf { deleted })
            .create()

    private fun errorsByTag(
        vararg counts: Counts,
        compared: Boolean = true,
    ): ErrorsByTag {
        val tagged = counts.filter { it.name != null }.map { tag(it.name!!, it.deleted) to it }
        val untagged = counts.singleOrNull { it.name == null }
        return ErrorsByTag.of(
            period,
            comparisonPeriod,
            errors = counts.sumOf { it.errors },
            previousErrors = counts.sumOf { it.previousErrors }.takeIf { compared },
            current =
                TagErrorCounts(
                    tagged.associate { (tag, count) ->
                        tag.id to count.errors
                    },
                    untagged?.errors ?: 0,
                ),
            previous =
                TagErrorCounts(
                    tagged.associate { (tag, count) -> tag.id to count.previousErrors },
                    untagged?.previousErrors ?: 0,
                ).takeIf { compared },
            tags = tagged.map { it.first },
        )
    }

    private fun names(rows: List<TagErrors>) = rows.map { it.tag?.name?.value }

    @Test
    fun givenDifferentErrors_whenOf_thenRanksByErrorsThenRiseThenNameWithUntaggedLastOfItsTie() {
        // When
        val result =
            errorsByTag(
                Counts(null, 1, 1),
                Counts("Vocabulario", 1, 1),
                Counts("Preposiciones", 3, 9),
                Counts("Gramática", 3, 3),
                Counts("Artículos", 1, 1),
                Counts("Tiempos verbales", 5, 4),
            )

        // Then
        assertThat(names(result.tags))
            .containsExactly("Tiempos verbales", "Gramática", "Preposiciones", "Artículos", "Vocabulario", null)
    }

    @Test
    fun givenATagNoLongerFailed_whenOf_thenItGoesLastWithZeroAndDown() {
        // When
        val result = errorsByTag(Counts("Collocations", 0, 3), Counts("Gramática", 1, 1))

        // Then
        assertThat(result.tags)
            .extracting({ it.tag?.name?.value }, { it.errors }, { it.previousErrors }, { it.trend })
            .containsExactly(
                tuple("Gramática", 1, 1, TagTrend.SAME),
                tuple("Collocations", 0, 3, TagTrend.DOWN),
            )
    }

    @Test
    fun givenTagsWithoutErrorsInEitherPeriodOrDeleted_whenOf_thenTheyAreLeftOut() {
        // When
        val result =
            errorsByTag(
                Counts("Ortografía", 0, 0),
                Counts("Artículos", 3, 5, deleted = true),
                Counts("Gramática", 2, 0),
            )

        // Then
        assertThat(names(result.tags)).containsExactly("Gramática")
        assertThat(result.tags.single().trend).isEqualTo(TagTrend.NEW)
        assertThat(result.mostImproved).isEmpty()
    }

    @Test
    fun givenUntaggedFirst_whenMostErrors_thenTheThreeFirstTagsWithoutIt() {
        // When
        val result =
            errorsByTag(
                Counts(null, 6, 0),
                Counts("Tiempos verbales", 5, 0),
                Counts("Gramática", 3, 0),
                Counts("Preposiciones", 3, 0),
                Counts("Vocabulario", 2, 0),
            )

        // Then
        assertThat(names(result.mostErrors)).containsExactly("Tiempos verbales", "Gramática", "Preposiciones")
    }

    @Test
    fun givenOnlyTwoTagsWithErrors_whenMostErrors_thenOnlyThoseTwo() {
        // When
        val result = errorsByTag(Counts("Gramática", 2, 0), Counts("Vocabulario", 1, 0), Counts("Artículos", 0, 4))

        // Then
        assertThat(names(result.mostErrors)).containsExactly("Gramática", "Vocabulario")
    }

    @Test
    fun givenFalls_whenMostImproved_thenTheLargestOfTagsWithAtLeastThreeErrorsBefore() {
        // When
        val result =
            errorsByTag(
                Counts("Vocabulario", 2, 4),
                Counts("Orden de palabras", 1, 2),
                Counts("Preposiciones", 3, 9),
                Counts("Collocations", 0, 3),
                Counts(null, 0, 12),
            )

        // Then
        assertThat(names(result.mostImproved)).containsExactly("Preposiciones", "Collocations", "Vocabulario")
    }

    @Test
    fun givenEqualFalls_whenMostImproved_thenByNameAndAtMostThree() {
        // When
        val result =
            errorsByTag(
                Counts("Vocabulario", 1, 4),
                Counts("Gramática", 1, 4),
                Counts("Artículos", 1, 4),
                Counts("Preposiciones", 1, 4),
            )

        // Then
        assertThat(names(result.mostImproved)).containsExactly("Artículos", "Gramática", "Preposiciones")
    }

    @Test
    fun givenAFallOfExactlyTenPercent_whenMostImproved_thenItIsDownButNotAnImprovement() {
        // When
        val result = errorsByTag(Counts("Gramática", 9, 10))

        // Then
        assertThat(result.tags.single().trend).isEqualTo(TagTrend.DOWN)
        assertThat(result.mostImproved).isEmpty()
    }

    @Test
    fun givenNothingToCompareWith_whenOf_thenNoVerdictsAndOnlyTheTagsWithErrorsNow() {
        // When
        val result = errorsByTag(Counts("Gramática", 2, 0), Counts("Artículos", 0, 0), compared = false)

        // Then
        assertThat(result.previousErrors).isNull()
        assertThat(result.tags)
            .extracting({ it.tag?.name?.value }, { it.previousErrors }, { it.trend })
            .containsExactly(tuple("Gramática", null, null))
        assertThat(result.mostImproved).isEmpty()
    }

    @Test
    fun givenAPeriodWithoutErrors_whenOf_thenOnlyShowsWhatIsNoLongerFailed() {
        // When
        val result = errorsByTag(Counts("Preposiciones", 0, 6), Counts(null, 0, 13))

        // Then
        assertThat(result.errors).isZero()
        assertThat(result.previousErrors).isEqualTo(19)
        assertThat(result.mostErrors).isEmpty()
        assertThat(names(result.tags)).containsExactly("Preposiciones", null)
        assertThat(result.tags.map { it.trend }).containsOnly(TagTrend.DOWN)
        assertThat(names(result.mostImproved)).containsExactly("Preposiciones")
    }
}
