package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.util.UUID

class ClassSessionOverviewTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val startedAt = Instant.parse("2026-10-14T18:00:00Z")
    private val session =
        ClassSession(ClassSessionId.new(), owner, null, null, startedAt, startedAt.plusSeconds(65 * 60))

    private fun entry(
        classSessionId: ClassSessionId = session.id,
        pending: Boolean = false,
        tagId: TagId = TagId.new(),
    ) = Entry.restore(
        id = EntryId.new(),
        ownerId = owner,
        type = EntryType.ERROR,
        originalText = EntryText.of("I have 30 years"),
        correctedText = EntryText.of("I am 30 years old"),
        explanation = Explanation.of("Because").takeUnless { pending },
        tagIds = if (pending) emptySet() else setOf(tagId),
        classSessionId = classSessionId,
        occurredAt = startedAt,
        createdAt = startedAt,
        updatedAt = startedAt,
    )

    @Test
    fun givenNoEntries_whenOf_thenEverythingIsZero() {
        val overview = ClassSessionOverview.of(session, emptyList())

        assertThat(overview.session).isEqualTo(session)
        assertThat(overview.durationMinutes).isEqualTo(65)
        assertThat(overview.stats).isEqualTo(ClassEntryStats(EntryCounts(0, 0), 0, 0))
    }

    @Test
    fun givenEntriesOfTheSession_whenOf_thenCountsThemAndThePendingOnes() {
        val entries = List(4) { entry() } + List(2) { entry(pending = true) }

        val overview = ClassSessionOverview.of(session, entries)

        assertThat(overview.stats.entryCount).isEqualTo(6)
        assertThat(overview.stats.counts).isEqualTo(EntryCounts(errors = 6, improvements = 0))
        assertThat(overview.stats.pendingCount).isEqualTo(2)
    }

    @Test
    fun givenActiveSession_whenOf_thenFails() {
        assertThrows<IllegalArgumentException> { ClassSessionOverview.of(session.copy(endedAt = null), emptyList()) }
    }

    @Test
    fun givenEntryOfAnotherSession_whenOf_thenFails() {
        assertThrows<IllegalArgumentException> {
            ClassSessionOverview.of(session, listOf(entry(classSessionId = ClassSessionId.new())))
        }
    }

    @Test
    fun givenTheSameEntries_whenOfOverviewAndSummary_thenTheyAgree() {
        val tag = Tag.create(owner, TagName.of("Gramática"), TagColor.INDIGO, startedAt)
        val entries = List(3) { entry(tagId = tag.id) } + entry(pending = true)

        val overview = ClassSessionOverview.of(session, entries)
        val summary = ClassSessionSummary.of(session, entries, listOf(tag))

        assertThat(overview.stats.counts).isEqualTo(summary.counts)
        assertThat(overview.stats.entryCount).isEqualTo(summary.entryCount)
        assertThat(overview.stats.pendingCount).isEqualTo(summary.pendingCount)
        assertThat(overview.durationMinutes).isEqualTo(summary.durationMinutes)
    }
}
