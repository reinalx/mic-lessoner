package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.util.UUID

class ClassSessionSummaryTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T19:05:00Z")
    private val session =
        ClassSession(ClassSessionId.new(), owner, null, null, Instant.parse("2026-10-14T18:00:00Z"), now)

    private fun tag(name: String) = Tag.create(owner, TagName.of(name), TagColor.INDIGO, now)

    private fun entry(
        explanation: String? = "Because",
        vararg tags: Tag,
    ) = Entry.register(
        owner,
        EntryText.of("I have 30 years"),
        EntryText.of("I am 30 years old"),
        explanation?.let { Explanation.of(it) },
        tags.map { it.id }.toSet(),
        null,
        now,
    )

    @Test
    fun givenNoEntries_whenOf_thenEverythingIsZero() {
        val summary = ClassSessionSummary.of(session, emptyList(), emptyList())

        assertThat(summary.session).isEqualTo(session)
        assertThat(summary.durationMinutes).isEqualTo(65)
        assertThat(summary.counts).isEqualTo(EntryCounts(0, 0))
        assertThat(summary.entryCount).isZero()
        assertThat(summary.pendingCount).isZero()
        assertThat(summary.topTags).isEmpty()
    }

    @Test
    fun givenActiveSession_whenOf_thenDurationIsNull() {
        val active = session.copy(endedAt = null)

        assertThat(ClassSessionSummary.of(active, emptyList(), emptyList()).durationMinutes).isNull()
    }

    @Test
    fun givenEntries_whenOf_thenCountsThemAndThePendingOnes() {
        val grammar = tag("Gramática")
        val entries =
            listOf(
                entry("Because", grammar),
                entry("Because", grammar),
                entry(null, grammar),
                entry("Because"),
                entry(null),
                entry("Because", grammar),
            )

        val summary = ClassSessionSummary.of(session, entries, listOf(grammar))

        assertThat(summary.entryCount).isEqualTo(6)
        assertThat(summary.counts).isEqualTo(EntryCounts(errors = 6, improvements = 0))
        assertThat(summary.pendingCount).isEqualTo(3)
    }

    @Test
    fun givenTiedTags_whenOf_thenTopThreeByCountThenName() {
        val grammar = tag("Gramática")
        val literal = tag("Traducción literal")
        val prepositions = tag("Preposiciones")
        val vocabulary = tag("Vocabulario")
        val entries =
            listOf(
                entry("Because", grammar, literal),
                entry("Because", grammar, prepositions),
                entry("Because", vocabulary),
            )

        val summary = ClassSessionSummary.of(session, entries, listOf(vocabulary, literal, prepositions, grammar))

        assertThat(summary.topTags.map { it.tag.name.value to it.entries })
            .containsExactly("Gramática" to 2L, "Preposiciones" to 1L, "Traducción literal" to 1L)
    }

    @Test
    fun givenFewerThanThreeTags_whenOf_thenOnlyTheUsedOnes() {
        val prepositions = tag("Preposiciones")
        val unused = tag("Vocabulario")

        val summary =
            ClassSessionSummary.of(
                session,
                listOf(entry("Because", prepositions)),
                listOf(prepositions, unused),
            )

        assertThat(summary.topTags.map { it.tag }).containsExactly(prepositions)
    }

    @Test
    fun givenEntriesWithoutTags_whenOf_thenNoTopTags() {
        assertThat(ClassSessionSummary.of(session, listOf(entry(), entry()), emptyList()).topTags).isEmpty()
    }

    @Test
    fun givenMissingTag_whenOf_thenFails() {
        val missing = tag("Gramática")

        assertThrows<IllegalArgumentException> {
            ClassSessionSummary.of(session, listOf(entry("Because", missing)), emptyList())
        }
    }

    @Test
    fun givenDeletedTag_whenOf_thenItDoesNotCount() {
        val articles = tag("Artículos").delete(now)
        val grammar = tag("Gramática")
        val entries = listOf(entry("Because", articles), entry("Because", articles, grammar))

        val summary = ClassSessionSummary.of(session, entries, listOf(articles, grammar))

        assertThat(summary.topTags.map { it.tag to it.entries }).containsExactly(grammar to 1L)
    }
}
