package com.proactivedevs.lessoner.application.ports.input.commands.renametag

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class RenameTagHandlerTest {
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val now = Instant.parse("2026-12-03T10:00:00Z")
    private val handler = RenameTagHandler(this.tagRepository, this.currentOwner)
    private val owner = OwnerId(UUID.randomUUID())
    private val tag = Tag.create(this.owner, TagName.of("Gramática"), this.now)

    @BeforeEach
    fun givenOwner() {
        every { currentOwner.get() } returns owner
        every { tagRepository.findById(owner, tag.id) } returns tag
        every { tagRepository.save(any()) } just runs
        every { tagRepository.countEntries(owner, tag.id) } returns 9
    }

    private fun rename(
        name: String,
        id: TagId = tag.id,
    ) = this.handler.execute(RenameTagCommand(id.value, name))

    private fun assertFails(
        code: String,
        block: () -> Unit,
    ) {
        assertThatThrownBy(block).isInstanceOfSatisfying(FunctionalException::class.java) {
            assertThat(it.code).isEqualTo(code)
        }
        verify(exactly = 0) { tagRepository.save(any()) }
    }

    @Test
    fun givenFreeName_whenExecute_thenRenamesAndReturnsTheCount() {
        every { tagRepository.findByName(owner, TagName.of("Grammar")) } returns null

        val result = rename("Grammar")

        val renamed = tag.rename(TagName.of("Grammar"))
        assertThat(result).isEqualTo(TagUsage(renamed, 9))
        verify { tagRepository.save(renamed) }
    }

    @Test
    fun givenSameTagWithOtherCaseOrAccents_whenExecute_thenRenames() {
        every { tagRepository.findByName(owner, TagName.of("GRAMATICA")) } returns tag

        assertThat(rename("GRAMATICA").tag.name.value).isEqualTo("GRAMATICA")
    }

    @Test
    fun givenNameOfAnotherTag_whenExecute_thenFailsAccordingToWhetherItIsDeleted() {
        val other = Tag.create(owner, TagName.of("Artículos"), now)
        every { tagRepository.findByName(owner, other.name) } returns other
        assertFails("TAG_NAME_IN_USE") { rename("Artículos") }

        every { tagRepository.findByName(owner, other.name) } returns other.delete(now)
        assertFails("TAG_NAME_DELETED") { rename("Artículos") }
    }

    @Test
    fun givenMissingOrDeletedTag_whenExecute_thenFailsWithTagNotFound() {
        val missing = TagId.new()
        every { tagRepository.findById(owner, missing) } returns null
        assertFails("TAG_NOT_FOUND") { rename("Grammar", missing) }

        every { tagRepository.findById(owner, tag.id) } returns tag.delete(now)
        assertFails("TAG_NOT_FOUND") { rename("Grammar") }
    }
}
