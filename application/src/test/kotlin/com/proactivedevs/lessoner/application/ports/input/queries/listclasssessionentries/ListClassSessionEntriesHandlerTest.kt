package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ListClassSessionEntriesHandlerTest {
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val entryRepository = mockk<EntryRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler =
        ListClassSessionEntriesHandler(
            this.classSessionRepository,
            this.entryRepository,
            TaggedEntries(this.tagRepository),
            this.currentOwner,
        )
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:00:00Z")
    private val session = ClassSession(ClassSessionId.new(), owner, null, null, now.minusSeconds(3600))
    private val grammar = Tag.create(owner, TagName.of("Gramática"), TagColor.INDIGO, now)

    private fun entry() =
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            setOf(grammar.id),
            session,
            now,
        )

    @Test
    fun givenOwnSession_whenExecute_thenReturnsItsEntriesWithTagsAndCounts() {
        // Given
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findById(owner, session.id) } returns session
        val entries = listOf(entry(), entry(), entry())
        every { entryRepository.findByClassSession(owner, session.id) } returns entries
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val result = this.handler.execute(ListClassSessionEntriesQuery(session.id.value))

        // Then
        assertThat(result.entries.map { it.entry }).isEqualTo(entries)
        assertThat(result.entries.map { it.tags }).allMatch { it == listOf(grammar) }
        assertThat(result.counts).isEqualTo(EntryCounts(errors = 3, improvements = 0))
    }

    @Test
    fun givenSessionWithoutEntries_whenExecute_thenReturnsEmptyAndZeroCounts() {
        // Given
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findById(owner, session.id) } returns session
        every { entryRepository.findByClassSession(owner, session.id) } returns emptyList()

        // When
        val result = this.handler.execute(ListClassSessionEntriesQuery(session.id.value))

        // Then
        assertThat(result.entries).isEmpty()
        assertThat(result.counts).isEqualTo(EntryCounts(0, 0))
    }

    @Test
    fun givenUnknownSession_whenExecute_thenFailsWithNotFoundWithoutReadingEntries() {
        // Given
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findById(owner, session.id) } returns null

        // When / Then
        assertThatThrownBy { this.handler.execute(ListClassSessionEntriesQuery(session.id.value)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
            }
        verify(exactly = 0) { entryRepository.findByClassSession(any(), any()) }
    }
}
