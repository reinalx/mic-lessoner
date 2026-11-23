package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ClassEntryStatsTest {
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T19:05:00Z")

    private fun entry(
        explanation: String?,
        tagged: Boolean,
        type: EntryType = EntryType.ERROR,
    ) = Entry.register(
        owner,
        EntryText.of("I have 30 years"),
        EntryText.of("I am 30 years old"),
        explanation?.let { Explanation.of(it) },
        if (tagged) setOf(TagId.new()) else emptySet(),
        null,
        now,
        type = type,
    )

    @Test
    fun givenNoEntries_whenOf_thenEverythingIsZero() {
        assertThat(ClassEntryStats.of(emptyList())).isEqualTo(ClassEntryStats(EntryCounts(0, 0), 0, 0))
    }

    @Test
    fun givenEntries_whenOf_thenCountsThemAndThePendingOnes() {
        val entries =
            listOf(
                entry("Because", tagged = true),
                entry("Because", tagged = true),
                entry(null, tagged = true),
                entry("Because", tagged = false),
                entry(null, tagged = false),
                entry("Because", tagged = true),
            )

        val stats = ClassEntryStats.of(entries)

        assertThat(stats.entryCount).isEqualTo(6)
        assertThat(stats.counts).isEqualTo(EntryCounts(errors = 6, improvements = 0))
        assertThat(stats.pendingCount).isEqualTo(3)
    }

    @Test
    fun givenAPendingImprovement_whenOf_thenItCountsAsImprovementAndPending() {
        val stats = ClassEntryStats.of(listOf(entry("Because", true), entry(null, false, EntryType.IMPROVEMENT)))

        assertThat(stats.counts).isEqualTo(EntryCounts(errors = 1, improvements = 1))
        assertThat(stats.pendingCount).isEqualTo(1)
    }
}
