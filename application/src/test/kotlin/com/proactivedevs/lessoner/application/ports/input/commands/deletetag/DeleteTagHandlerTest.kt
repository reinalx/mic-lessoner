package com.proactivedevs.lessoner.application.ports.input.commands.deletetag

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class DeleteTagHandlerTest {
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val now = Instant.parse("2026-12-03T10:00:00Z")
    private val handler = DeleteTagHandler(this.tagRepository, this.currentOwner, Clock.fixed(this.now, ZoneOffset.UTC))
    private val owner = OwnerId(UUID.randomUUID())
    private val tag = Tag.create(this.owner, TagName.of("Gramática"), this.now)

    @BeforeEach
    fun givenOwner() {
        every { currentOwner.get() } returns owner
        every { tagRepository.save(any()) } just runs
    }

    @Test
    fun givenTag_whenExecute_thenMarksItDeletedNow() {
        every { tagRepository.findById(owner, tag.id) } returns tag

        this.handler.execute(DeleteTagCommand(tag.id.value))

        verify { tagRepository.save(tag.delete(now)) }
    }

    @Test
    fun givenDeletedTag_whenExecute_thenDoesNotSave() {
        every { tagRepository.findById(owner, tag.id) } returns tag.delete(now)

        this.handler.execute(DeleteTagCommand(tag.id.value))

        verify(exactly = 0) { tagRepository.save(any()) }
    }

    @Test
    fun givenMissingTag_whenExecute_thenFailsWithTagNotFound() {
        val missing = TagId.new()
        every { tagRepository.findById(owner, missing) } returns null

        assertThatThrownBy { this.handler.execute(DeleteTagCommand(missing.value)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo("TAG_NOT_FOUND")
            }
    }
}
