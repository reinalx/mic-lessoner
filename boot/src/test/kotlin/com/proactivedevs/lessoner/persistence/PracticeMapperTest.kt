package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ReviewItemDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.PracticeMapperImpl
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.ValueObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.test.util.ReflectionTestUtils
import java.time.Instant
import java.util.UUID

class PracticeMapperTest {
    private val mapper =
        PracticeMapperImpl().also {
            ReflectionTestUtils.setField(it, "valueObjectMapper", ValueObjectMapper())
        }

    @Test
    fun givenAReviewItemRow_whenMapped_thenKeepsEveryField() {
        // Given
        val entryId = UUID.randomUUID()
        val ownerId = UUID.randomUUID()
        val reviewedAt = Instant.parse("2026-12-01T10:15:30Z")
        val dueAt = Instant.parse("2027-01-30T10:15:30Z")
        val db = ReviewItemDb(entryId, ownerId, 4, true, reviewedAt, dueAt)

        // When
        val item = this.mapper.toReviewItem(db)

        // Then
        assertThat(item).isEqualTo(
            ReviewItem(EntryId(entryId), OwnerId(ownerId), MemoryState(ReviewLevel(4), true, reviewedAt, dueAt)),
        )
    }
}
