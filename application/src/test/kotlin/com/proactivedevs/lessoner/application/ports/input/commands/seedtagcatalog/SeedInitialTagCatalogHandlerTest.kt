package com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class SeedInitialTagCatalogHandlerTest {
    private val tagRepository = mockk<TagRepository>()
    private val now = Instant.parse("2026-10-14T10:00:00Z")
    private val handler = SeedInitialTagCatalogHandler(this.tagRepository, Clock.fixed(this.now, ZoneOffset.UTC))
    private val ownerUuid = UUID.randomUUID()
    private val owner = OwnerId(this.ownerUuid)

    @Test
    fun givenCatalogNotSeeded_whenExecute_thenSavesTheTwelveTagsOfTheOwnerWithTheClockDate() {
        // Given
        every { tagRepository.claimInitialCatalog(owner, now) } returns true
        val saved = slot<List<Tag>>()
        every { tagRepository.saveAll(capture(saved)) } just runs

        // When
        this.handler.execute(SeedInitialTagCatalogCommand(ownerUuid))

        // Then
        assertThat(saved.captured).hasSize(12)
        assertThat(saved.captured).allSatisfy {
            assertThat(it.ownerId).isEqualTo(owner)
            assertThat(it.createdAt).isEqualTo(now)
        }
    }

    @Test
    fun givenCatalogAlreadySeeded_whenExecute_thenSavesNothing() {
        // Given
        every { tagRepository.claimInitialCatalog(owner, now) } returns false

        // When
        this.handler.execute(SeedInitialTagCatalogCommand(ownerUuid))

        // Then
        verify(exactly = 0) { tagRepository.saveAll(any()) }
    }
}
