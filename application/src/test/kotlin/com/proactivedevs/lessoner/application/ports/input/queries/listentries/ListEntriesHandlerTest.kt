package com.proactivedevs.lessoner.application.ports.input.queries.listentries

import com.proactivedevs.lessoner.application.ports.output.entry.ClassSessionFilter
import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.readmodels.entry.TagHighlight
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class ListEntriesHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler =
        ListEntriesHandler(this.entryRepository, TaggedEntries(this.tagRepository), this.currentOwner)
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:00:00Z")
    private val grammar = Tag.create(owner, TagName.of("Gramática"), TagColor.INDIGO, now)

    private fun entry() =
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            setOf(grammar.id),
            null,
            now,
        )

    @Test
    fun givenPage_whenExecute_thenKeepsTheRepositoryOrderWithTagsAndPaging() {
        // Given
        every { currentOwner.get() } returns owner
        val entries = listOf(entry(), entry(), entry())
        every { entryRepository.findPage(owner, EntryFilters(), 1, 3) } returns SearchResult(entries, 10, 4, 1, 3)
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val result = this.handler.execute(ListEntriesQuery(EntryFilters(), page = 1, size = 3))

        // Then
        assertThat(result.items.map { it.entry.entry }).isEqualTo(entries)
        assertThat(result.items.map { it.entry.tags }).allMatch { it == listOf(grammar) }
        assertThat(result.items.map { it.highlight }).containsOnlyNulls()
        assertThat(result.totalElements).isEqualTo(10)
        assertThat(result.totalPages).isEqualTo(4)
        assertThat(result.page).isEqualTo(1)
        assertThat(result.size).isEqualTo(3)
        verify(exactly = 1) { tagRepository.findAllByIds(any(), any()) }
    }

    @Test
    fun givenEmptyPage_whenExecute_thenReturnsNoItemsWithoutReadingTags() {
        // Given
        every { currentOwner.get() } returns owner
        every { entryRepository.findPage(owner, EntryFilters(), 0, 20) } returns SearchResult(emptyList(), 0, 0, 0, 20)

        // When
        val result = this.handler.execute(ListEntriesQuery(EntryFilters(), page = 0, size = 20))

        // Then
        assertThat(result.items).isEmpty()
        assertThat(result.totalElements).isZero()
        verify(exactly = 0) { tagRepository.findAllByIds(any(), any()) }
    }

    @Test
    fun givenPendingFilter_whenExecute_thenPassesItToTheRepository() {
        // Given
        every { currentOwner.get() } returns owner
        val filters = EntryFilters(pending = true)
        every { entryRepository.findPage(owner, filters, 2, 5) } returns SearchResult(emptyList(), 0, 0, 2, 5)

        // When
        this.handler.execute(ListEntriesQuery(filters, page = 2, size = 5))

        // Then
        verify(exactly = 1) { entryRepository.findPage(owner, filters, 2, 5) }
    }

    @Test
    fun givenEveryFilter_whenExecute_thenPassesThemToTheRepositoryWithTheCurrentOwner() {
        // Given
        every { currentOwner.get() } returns owner
        val filters =
            EntryFilters(
                pending = false,
                period =
                    OccurrencePeriod.of(
                        LocalDate.of(2026, 10, 1),
                        LocalDate.of(2026, 10, 31),
                        ZoneId.of("Europe/Madrid"),
                    ),
                type = EntryType.IMPROVEMENT,
                tagIds = setOf(grammar.id),
                classSession = ClassSessionFilter.Of(ClassSessionId(UUID.randomUUID())),
            )
        every { entryRepository.findPage(owner, filters, 0, 20) } returns SearchResult(emptyList(), 0, 0, 0, 20)

        // When
        this.handler.execute(ListEntriesQuery(filters, page = 0, size = 20))

        // Then
        verify(exactly = 1) { entryRepository.findPage(owner, filters, 0, 20) }
    }

    @Test
    fun givenSearch_whenExecute_thenHighlightsTheTextsAndOnlyTheMatchingTags() {
        // Given
        every { currentOwner.get() } returns owner
        val prepositions = Tag.create(owner, TagName.of("Preposiciones"), TagColor.INDIGO, now)
        val entry =
            Entry.register(
                owner,
                EntryText.of("Prepo is short"),
                EntryText.of("Nothing here"),
                Explanation.ofNullable("A prepo test"),
                setOf(grammar.id, prepositions.id),
                null,
                now,
            )
        val filters = EntryFilters(pending = true, search = EntrySearch.of("prepo"))
        every { entryRepository.findPage(owner, filters, 0, 20) } returns SearchResult(listOf(entry), 7, 1, 0, 20)
        every { tagRepository.findAllByIds(owner, any()) } returns listOf(grammar, prepositions)

        // When
        val result = this.handler.execute(ListEntriesQuery(filters, page = 0, size = 20))

        // Then
        val highlight = result.items.single().highlight!!
        assertThat(highlight.entryId).isEqualTo(entry.id)
        assertThat(highlight.originalText).containsExactly(TextRange(0, 5))
        assertThat(highlight.correctedText).isEmpty()
        assertThat(highlight.explanation).containsExactly(TextRange(2, 7))
        assertThat(highlight.tags).containsExactly(TagHighlight(prepositions.id, listOf(TextRange(0, 5))))
        assertThat(result.totalElements).isEqualTo(7)
        assertThat(result.totalPages).isEqualTo(1)
        verify(exactly = 1) { entryRepository.findPage(owner, filters, 0, 20) }
    }

    @Test
    fun givenEntryThatOnlyMatchesByItsClassSession_whenExecute_thenHighlightsNothing() {
        // Given
        every { currentOwner.get() } returns owner
        val filters = EntryFilters(search = EntrySearch.of("sarah"))
        val entry = entry()
        every { entryRepository.findPage(owner, filters, 0, 20) } returns SearchResult(listOf(entry), 1, 1, 0, 20)
        every { tagRepository.findAllByIds(owner, setOf(grammar.id)) } returns listOf(grammar)

        // When
        val result = this.handler.execute(ListEntriesQuery(filters, page = 0, size = 20))

        // Then
        val highlight = result.items.single().highlight!!
        assertThat(highlight.originalText).isEmpty()
        assertThat(highlight.correctedText).isEmpty()
        assertThat(highlight.explanation).isEmpty()
        assertThat(highlight.tags).isEmpty()
    }
}
