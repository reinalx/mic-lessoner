package com.proactivedevs.lessoner.application.ports.input.queries.getentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class GetEntryHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val practiceRepository = mockk<PracticeRepository>()
    private val handler =
        GetEntryHandler(
            this.entryRepository,
            this.classSessionRepository,
            this.currentOwner,
            TaggedEntries(this.tagRepository),
            this.practiceRepository,
        )
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-11-21T19:05:00Z")
    private val grammar = Tag.create(owner, TagName.of("Gramática"), now)

    private fun entry(classSession: ClassSession?) =
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            setOf(grammar.id),
            classSession,
            now,
        )

    @Test
    fun givenEntryInAClass_whenExecute_thenReturnsItWithItsTagsAndClass() {
        // Given
        val session = ClassSession(ClassSessionId.new(), owner, null, null, now, null)
        val entry = entry(session)
        every { currentOwner.get() } returns owner
        every { entryRepository.findById(owner, entry.id) } returns entry
        every { classSessionRepository.findById(owner, session.id) } returns session
        every { practiceRepository.findReviewItem(owner, entry.id) } returns null
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val detail = this.handler.execute(GetEntryQuery(entry.id.value))

        // Then
        assertThat(detail.tagged.entry).isEqualTo(entry)
        assertThat(detail.tagged.tags).containsExactly(grammar)
        assertThat(detail.classSession).isEqualTo(session)
        assertThat(detail.review).isNull()
    }

    @Test
    fun givenEntryWithoutClass_whenExecute_thenDoesNotLookForAClass() {
        // Given
        val entry = entry(null)
        val memory = MemoryState.reviewed(ReviewLevel(2), false, now)
        every { practiceRepository.findReviewItem(owner, entry.id) } returns ReviewItem(entry.id, owner, memory)
        every { currentOwner.get() } returns owner
        every { entryRepository.findById(owner, entry.id) } returns entry
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val detail = this.handler.execute(GetEntryQuery(entry.id.value))

        // Then
        assertThat(detail.classSession).isNull()
        assertThat(detail.review).isEqualTo(memory)
        verify(exactly = 0) { classSessionRepository.findById(any(), any()) }
    }

    @Test
    fun givenUnknownEntry_whenExecute_thenThrowsEntryNotFoundWithoutReadingClassesOrTags() {
        // Given
        val id = UUID.randomUUID()
        every { currentOwner.get() } returns owner
        every { entryRepository.findById(owner, any()) } returns null

        // When / Then
        assertThatThrownBy { this.handler.execute(GetEntryQuery(id)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.ENTRY_NOT_FOUND.code)
            }
        verify(exactly = 0) { classSessionRepository.findById(any(), any()) }
        verify(exactly = 0) { tagRepository.findAllByIds(any(), any()) }
    }
}
