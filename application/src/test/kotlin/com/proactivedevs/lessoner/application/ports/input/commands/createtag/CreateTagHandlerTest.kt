package com.proactivedevs.lessoner.application.ports.input.commands.createtag

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class CreateTagHandlerTest {
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val now = Instant.parse("2026-12-03T10:00:00Z")
    private val handler = CreateTagHandler(this.tagRepository, this.currentOwner, Clock.fixed(this.now, ZoneOffset.UTC))
    private val owner = OwnerId(UUID.randomUUID())
    private val tag = Tag.create(this.owner, TagName.of("Gramática"), this.now)

    @BeforeEach
    fun givenOwner() {
        every { currentOwner.get() } returns owner
        every { tagRepository.save(any()) } just runs
    }

    @Test
    fun givenNewName_whenExecute_thenSavesASlateTag() {
        // Given
        every { tagRepository.findByName(owner, TagName.of("Inglés de oficina")) } returns null
        val saved = slot<Tag>()
        every { tagRepository.save(capture(saved)) } just runs

        // When
        val result = this.handler.execute(CreateTagCommand("  Inglés   de oficina "))

        // Then
        assertThat(saved.captured.name.value).isEqualTo("Inglés de oficina")
        assertThat(saved.captured.color).isEqualTo(TagColor.SLATE)
        assertThat(result).isEqualTo(TagCreation(TagUsage(saved.captured, 0), recovered = false))
    }

    @Test
    fun givenNameOfDeletedTag_whenExecute_thenRecoversItWithItsNameAndEntries() {
        // Given
        every { tagRepository.findByName(owner, TagName.of("gramatica")) } returns tag.delete(now)
        every { tagRepository.countEntries(owner, tag.id) } returns 5

        // When
        val result = this.handler.execute(CreateTagCommand("gramatica"))

        // Then
        assertThat(result).isEqualTo(TagCreation(TagUsage(tag, 5), recovered = true))
        verify { tagRepository.save(tag) }
    }

    @Test
    fun givenNameInUse_whenExecute_thenFailsWithoutSaving() {
        // Given
        every { tagRepository.findByName(owner, TagName.of("gramatica")) } returns tag

        // When / Then
        assertThatThrownBy { this.handler.execute(CreateTagCommand("gramatica")) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo("TAG_NAME_IN_USE")
                assertThat(it.details)
                    .containsEntry("tagId", tag.id.value.toString())
                    .containsEntry("name", "Gramática")
            }
        verify(exactly = 0) { tagRepository.save(any()) }
    }
}
