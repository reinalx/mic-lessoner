package com.proactivedevs.lessoner.application.readmodels.entry

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class TaggedEntriesTest {
    private val tagRepository = mockk<TagRepository>()
    private val taggedEntries = TaggedEntries(this.tagRepository)
    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:00:00Z")
    private val grammar = tag("Gramática")
    private val vocabulary = tag("Vocabulario")
    private val spelling = tag("Ortografía")

    private fun tag(name: String) = Tag.create(this.owner, TagName.of(name), TagColor.INDIGO, this.now)

    private fun entry(vararg tags: Tag) =
        Entry.register(
            this.owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            null,
            tags.map { it.id }.toSet(),
            null,
            this.now,
        )

    @Test
    fun givenSeveralEntries_whenOf_thenLoadsAllTheirTagsInOneCallAndOrdersThemByName() {
        // Given
        val first = entry(vocabulary, grammar)
        val second = entry(grammar, spelling)
        val third = entry()
        every { tagRepository.findAllByIds(owner, any()) } returns listOf(vocabulary, grammar, spelling)

        // When
        val result = this.taggedEntries.of(owner, listOf(first, second, third))

        // Then
        assertThat(result.map { it.tags }).containsExactly(
            listOf(grammar, vocabulary),
            listOf(grammar, spelling),
            emptyList(),
        )
        verify(exactly = 1) {
            tagRepository.findAllByIds(owner, setOf(vocabulary.id, grammar.id, spelling.id))
        }
    }

    @Test
    fun givenEntriesWithoutTags_whenOf_thenDoesNotQueryTheRepository() {
        // When
        val result = this.taggedEntries.of(owner, entry())

        // Then
        assertThat(result.tags).isEmpty()
        verify(exactly = 0) { tagRepository.findAllByIds(any(), any()) }
    }

    @Test
    fun givenMissingIds_whenTagsOf_thenFailsWithExactlyThoseIds() {
        // Given
        val missing = TagId.new()
        every { tagRepository.findAllByIds(owner, setOf(grammar.id, missing)) } returns listOf(grammar)

        // When / Then
        assertThatThrownBy { this.taggedEntries.tagsOf(owner, setOf(grammar.id, missing)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.TAG_NOT_FOUND.code)
                assertThat(it.details).containsEntry("tagIds", listOf(missing.value.toString()))
            }
    }

    @Test
    fun givenDeletedTag_whenAssignable_thenOnlyAcceptedIfKept() {
        val deleted = spelling.delete(now)
        every { tagRepository.findAllByIds(owner, setOf(deleted.id)) } returns listOf(deleted)

        assertThatThrownBy { this.taggedEntries.assignable(owner, setOf(deleted.id)) }
            .isInstanceOf(FunctionalException::class.java)
        assertThat(this.taggedEntries.assignable(owner, setOf(deleted.id), setOf(deleted.id))).containsExactly(deleted)
        assertThat(this.taggedEntries.tagsOf(owner, setOf(deleted.id))).containsExactly(deleted)
    }
}
