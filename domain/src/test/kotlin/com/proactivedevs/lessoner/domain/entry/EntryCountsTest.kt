package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class EntryCountsTest {
    private fun entry() =
        Entry.register(
            OwnerId(UUID.randomUUID()),
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            setOf(TagId.new()),
            null,
            Instant.parse("2026-10-14T10:15:30Z"),
        )

    @Test
    fun givenNoEntries_whenOf_thenBothCountsAreZero() {
        assertThat(EntryCounts.of(emptyList())).isEqualTo(EntryCounts(0, 0))
    }

    @Test
    fun givenFourEntries_whenOf_thenAllCountAsErrors() {
        assertThat(EntryCounts.of(List(4) { entry() })).isEqualTo(EntryCounts(errors = 4, improvements = 0))
    }
}
