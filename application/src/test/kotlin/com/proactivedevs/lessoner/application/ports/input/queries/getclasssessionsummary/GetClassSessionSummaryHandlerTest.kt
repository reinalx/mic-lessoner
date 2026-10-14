package com.proactivedevs.lessoner.application.ports.input.queries.getclasssessionsummary

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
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

class GetClassSessionSummaryHandlerTest {
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val entryRepository = mockk<EntryRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler =
        GetClassSessionSummaryHandler(
            this.classSessionRepository,
            this.entryRepository,
            TaggedEntries(this.tagRepository),
            this.currentOwner,
        )
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T19:05:00Z")
    private val session =
        ClassSession(ClassSessionId.new(), owner, null, null, Instant.parse("2026-10-14T18:00:00Z"), now)
    private val grammar = Tag.create(owner, TagName.of("Gramática"), TagColor.INDIGO, now)
    private val vocabulary = Tag.create(owner, TagName.of("Vocabulario"), TagColor.GREEN, now)

    private fun entry(vararg tags: Tag) =
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            tags.map { it.id }.toSet(),
            null,
            now,
        )

    private fun givenOwnSession() {
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findById(owner, session.id) } returns session
    }

    @Test
    fun givenOwnSession_whenExecute_thenSummarizesItsEntriesLoadingTheTagsOnce() {
        // Given
        givenOwnSession()
        val entries = listOf(entry(grammar, vocabulary), entry(grammar), entry())
        every { entryRepository.findByClassSession(owner, session.id) } returns entries
        every { tagRepository.findAllByIds(owner, setOf(grammar.id, vocabulary.id)) } returns
            listOf(grammar, vocabulary)

        // When
        val summary = this.handler.execute(GetClassSessionSummaryQuery(session.id.value))

        // Then
        assertThat(summary.session).isEqualTo(session)
        assertThat(summary.durationMinutes).isEqualTo(65)
        assertThat(summary.entryCount).isEqualTo(3)
        assertThat(summary.pendingCount).isEqualTo(3)
        assertThat(summary.topTags.map { it.tag to it.entries }).containsExactly(grammar to 2L, vocabulary to 1L)
        verify(exactly = 1) { tagRepository.findAllByIds(any(), any()) }
    }

    @Test
    fun givenEntriesWithoutTags_whenExecute_thenDoesNotLoadTags() {
        // Given
        givenOwnSession()
        every { entryRepository.findByClassSession(owner, session.id) } returns listOf(entry())

        // When
        val summary = this.handler.execute(GetClassSessionSummaryQuery(session.id.value))

        // Then
        assertThat(summary.topTags).isEmpty()
        verify(exactly = 0) { tagRepository.findAllByIds(any(), any()) }
    }

    @Test
    fun givenUnknownSession_whenExecute_thenFailsWithNotFoundWithoutReadingEntries() {
        // Given
        every { currentOwner.get() } returns owner
        every { classSessionRepository.findById(owner, session.id) } returns null

        // When / Then
        assertThatThrownBy { this.handler.execute(GetClassSessionSummaryQuery(session.id.value)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
            }
        verify(exactly = 0) { entryRepository.findByClassSession(any(), any()) }
    }
}
