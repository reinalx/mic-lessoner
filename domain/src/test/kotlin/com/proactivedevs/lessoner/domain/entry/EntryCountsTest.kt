package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class EntryCountsTest {
    private fun entry(type: EntryType = EntryType.ERROR) =
        Entry.register(
            OwnerId(UUID.randomUUID()),
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            setOf(TagId.new()),
            null,
            Instant.parse("2026-10-14T10:15:30Z"),
            type = type,
        )

    @Test
    fun givenNoEntries_whenOf_thenBothCountsAreZero() {
        assertThat(EntryCounts.of(emptyList())).isEqualTo(EntryCounts(0, 0))
    }

    @Test
    fun givenFourErrors_whenOf_thenAllCountAsErrors() {
        assertThat(EntryCounts.of(List(4) { entry() })).isEqualTo(EntryCounts(errors = 4, improvements = 0))
    }

    @Test
    fun givenErrorsAndImprovements_whenOf_thenCountsByType() {
        val entries = List(3) { entry() } + entry(EntryType.IMPROVEMENT)

        assertThat(EntryCounts.of(entries)).isEqualTo(EntryCounts(errors = 3, improvements = 1))
    }
}
