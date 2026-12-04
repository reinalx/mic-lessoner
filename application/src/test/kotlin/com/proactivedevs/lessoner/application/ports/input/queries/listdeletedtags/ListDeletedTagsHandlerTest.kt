package com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ListDeletedTagsHandlerTest {
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = ListDeletedTagsHandler(this.tagRepository, this.currentOwner)
    private val owner = OwnerId(UUID.randomUUID())

    private fun usage(
        name: String,
        entries: Long,
    ) = TagUsage(Tag.create(this.owner, TagName.of(name), Instant.parse("2026-12-03T10:00:00Z")), entries)

    @Test
    fun givenDeletedTags_whenExecute_thenOrderedByName() {
        // Given
        val idioms = usage("Modismos", 5)
        val articles = usage("Artículos", 0)
        every { currentOwner.get() } returns owner
        every { tagRepository.findUsages(owner, true) } returns listOf(idioms, articles)

        // When / Then
        assertThat(this.handler.execute(ListDeletedTagsQuery)).containsExactly(articles, idioms)
    }
}
