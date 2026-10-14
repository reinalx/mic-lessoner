package com.proactivedevs.lessoner.apirest.tags

import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsUseCase
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Instant
import java.util.UUID

@WebMvcTest(controllers = [TagsController::class])
@Import(TagRestMapperImpl::class, TagsControllerTest.UseCases::class)
class TagsControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var listTagsUseCase: ListTagsUseCase

    private fun tag(
        name: String,
        color: TagColor,
    ) = Tag.create(OwnerId(UUID.randomUUID()), TagName.of(name), color, Instant.parse("2026-10-14T10:00:00Z"))

    @Test
    fun listTags_respondsOkWithTheTagsInTheOrderOfTheUseCaseAndTheColorKey() {
        // Given
        val vocabulary = tag("Vocabulario", TagColor.PINK)
        val spelling = tag("Ortografía", TagColor.SLATE)
        every { listTagsUseCase.execute(ListTagsQuery) } returns listOf(vocabulary, spelling)

        // When / Then
        mockMvc.get("/api/tags").andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].id") { value(vocabulary.id.value.toString()) }
            jsonPath("$[0].name") { value("Vocabulario") }
            jsonPath("$[0].color") { value("PINK") }
            jsonPath("$[1].name") { value("Ortografía") }
            jsonPath("$[1].color") { value("SLATE") }
        }
    }

    @TestConfiguration
    class UseCases {
        @Bean
        fun listTagsUseCase(): ListTagsUseCase = mockk()
    }
}
