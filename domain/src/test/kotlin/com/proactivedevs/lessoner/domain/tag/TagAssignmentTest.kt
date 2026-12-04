package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class TagAssignmentTest {
    private val now = Instant.parse("2026-12-03T10:00:00Z")
    private val owner = OwnerId(UUID.randomUUID())
    private val active = Tag.create(owner, TagName.of("Gramática"), now)
    private val deleted = Tag.create(owner, TagName.of("Artículos"), now).delete(now)

    @Test
    fun givenUnknownIdAndDeletedTagNotKept_whenMissing_thenBothAreMissing() {
        val unknown = TagId.new()

        val missing = TagAssignment.missing(setOf(active.id, deleted.id, unknown), listOf(active, deleted))

        assertThat(missing).containsExactlyInAnyOrder(deleted.id, unknown)
    }

    @Test
    fun givenKeptDeletedTag_whenMissing_thenNothingIsMissing() {
        val missing =
            TagAssignment.missing(setOf(active.id, deleted.id), listOf(active, deleted), kept = setOf(deleted.id))

        assertThat(missing).isEmpty()
    }
}
