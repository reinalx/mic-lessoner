package com.proactivedevs.lessoner.application.ports.input.queries.listtags

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ListTagsHandlerTest {
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = ListTagsHandler(this.tagRepository, this.currentOwner)
    private val owner = OwnerId(UUID.randomUUID())

    private fun tag(name: String) =
        Tag.create(this.owner, TagName.of(name), TagColor.INDIGO, Instant.parse("2026-10-14T10:00:00Z"))

    @Test
    fun givenUsages_whenExecute_thenReturnsTagsMostUsedFirst() {
        // Given
        val grammar = tag("Gramática")
        val vocabulary = tag("Vocabulario")
        val spelling = tag("Ortografía")
        every { currentOwner.get() } returns owner
        every { tagRepository.findUsages(owner, false) } returns
            listOf(TagUsage(grammar, 1), TagUsage(vocabulary, 4), TagUsage(spelling, 1))

        // When
        val result = this.handler.execute(ListTagsQuery)

        // Then
        assertThat(result).containsExactly(TagUsage(vocabulary, 4), TagUsage(grammar, 1), TagUsage(spelling, 1))
    }

    @Test
    fun givenNoSession_whenExecute_thenPropagatesWithoutTouchingTheRepository() {
        // Given
        every { currentOwner.get() } throws FunctionalException(ErrorCode.UNAUTHENTICATED)

        // When / Then
        assertThatThrownBy { this.handler.execute(ListTagsQuery) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.UNAUTHENTICATED.code)
            }
        verify(exactly = 0) { tagRepository.findUsages(any(), any()) }
    }
}
