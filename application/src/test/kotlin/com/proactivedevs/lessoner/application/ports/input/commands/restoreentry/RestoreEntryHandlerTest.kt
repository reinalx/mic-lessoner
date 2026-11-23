package com.proactivedevs.lessoner.application.ports.input.commands.restoreentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class RestoreEntryHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val tagRepository = mockk<TagRepository>()
    private val handler =
        RestoreEntryHandler(
            this.entryRepository,
            this.classSessionRepository,
            this.currentOwner,
            TaggedEntries(this.tagRepository),
        )
    private val owner = Instancio.create(OwnerId::class.java)
    private val registeredAt = Instant.parse("2026-11-21T10:00:00Z")
    private val grammar = Tag.create(this.owner, TagName.of("Gramática"), TagColor.INDIGO, this.registeredAt)
    private val entry =
        Entry.register(
            this.owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            Explanation.of("Age goes with to be"),
            setOf(this.grammar.id),
            null,
            this.registeredAt,
        )

    @BeforeEach
    fun setUp() {
        every { currentOwner.get() } returns owner
        every { classSessionRepository.lockOwner(owner) } just runs
    }

    @Test
    fun givenDeletedEntry_whenExecute_thenLocksOwnerRestoresItAndReturnsItWithItsTags() {
        // Given
        every { entryRepository.restore(owner, entry.id) } returns true
        every { entryRepository.findForUpdate(owner, entry.id) } returns entry
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val result = this.handler.execute(RestoreEntryCommand(this.entry.id.value))

        // Then
        assertThat(result.entry).isEqualTo(this.entry)
        assertThat(result.tags).containsExactly(this.grammar)
        verifyOrder {
            classSessionRepository.lockOwner(owner)
            entryRepository.restore(owner, entry.id)
        }
    }

    @Test
    fun givenEntryNotRestored_whenExecute_thenFailsWithEntryNotFound() {
        // Given
        every { entryRepository.restore(owner, entry.id) } returns false

        // When / Then
        assertThatThrownBy { this.handler.execute(RestoreEntryCommand(this.entry.id.value)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.ENTRY_NOT_FOUND.code)
            }
        verify(exactly = 0) { entryRepository.findForUpdate(any(), any()) }
    }
}
