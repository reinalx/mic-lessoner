package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class TagTest {
    private val now = Instant.parse("2026-12-03T10:00:00Z")
    private val tag = Tag.create(OwnerId(UUID.randomUUID()), TagName.of("Modismos"), this.now)

    @Test
    fun create_withoutColor_isSlateAndNotDeleted() {
        assertThat(tag.color).isEqualTo(TagColor.SLATE)
        assertThat(tag.isDeleted).isFalse()
    }

    @Test
    fun givenDeletedTag_whenDeleteAgain_thenKeepsTheFirstDate() {
        val deleted = tag.delete(now)

        assertThat(deleted.delete(now.plusSeconds(60)).deletedAt).isEqualTo(now)
    }

    @Test
    fun givenDeletedTag_whenRecover_thenIsTheSameTagAsBefore() {
        assertThat(tag.delete(now).recover()).isEqualTo(tag)
    }

    @Test
    fun rename_keepsColorAndCreationDate() {
        val renamed = tag.rename(TagName.of("Idioms"))

        assertThat(renamed.name.value).isEqualTo("Idioms")
        assertThat(renamed.color).isEqualTo(tag.color)
        assertThat(renamed.createdAt).isEqualTo(tag.createdAt)
    }

    @Test
    fun nameConflict_tellsWhetherTheTagIsDeleted() {
        assertThat(tag.nameConflict().code).isEqualTo("TAG_NAME_IN_USE")
        assertThat(tag.delete(now).nameConflict().code).isEqualTo("TAG_NAME_DELETED")
        assertThat(tag.nameConflict().details)
            .containsEntry("tagId", tag.id.value.toString())
            .containsEntry("name", "Modismos")
    }
}
