package com.proactivedevs.lessoner.apirest.tags

import com.proactivedevs.lessoner.application.ports.input.commands.createtag.CreateTagCommand
import com.proactivedevs.lessoner.application.ports.input.commands.createtag.CreateTagUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.createtag.TagCreation
import com.proactivedevs.lessoner.application.ports.input.commands.deletetag.DeleteTagCommand
import com.proactivedevs.lessoner.application.ports.input.commands.deletetag.DeleteTagUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.renametag.RenameTagCommand
import com.proactivedevs.lessoner.application.ports.input.commands.renametag.RenameTagUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags.ListDeletedTagsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags.ListDeletedTagsUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsUseCase
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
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
        every { listTagsUseCase.execute(ListTagsQuery) } returns listOf(TagUsage(vocabulary, 4), TagUsage(spelling, 0))

        // When / Then
        mockMvc.get("/api/tags").andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].id") { value(vocabulary.id.value.toString()) }
            jsonPath("$[0].name") { value("Vocabulario") }
            jsonPath("$[0].color") { value("PINK") }
            jsonPath("$[1].name") { value("Ortografía") }
            jsonPath("$[1].color") { value("SLATE") }
            jsonPath("$[0].entryCount") { value(4) }
        }
    }

    @Autowired
    private lateinit var listDeletedTagsUseCase: ListDeletedTagsUseCase

    @Autowired
    private lateinit var createTagUseCase: CreateTagUseCase

    @Autowired
    private lateinit var renameTagUseCase: RenameTagUseCase

    @Autowired
    private lateinit var deleteTagUseCase: DeleteTagUseCase

    @Test
    fun listDeletedTags_respondsOkWithTheirCount() {
        every { listDeletedTagsUseCase.execute(ListDeletedTagsQuery) } returns
            listOf(TagUsage(tag("Modismos", TagColor.SLATE), 5))

        mockMvc.get("/api/tags/deleted").andExpect {
            status { isOk() }
            jsonPath("$[0].name") { value("Modismos") }
            jsonPath("$[0].entryCount") { value(5) }
        }
    }

    @Test
    fun createTag_respondsCreatedForANewTagAndOkForARecoveredOne() {
        val idioms = tag("Modismos", TagColor.SLATE)
        every { createTagUseCase.execute(CreateTagCommand("Modismos")) } returnsMany
            listOf(TagCreation(TagUsage(idioms, 0), false), TagCreation(TagUsage(idioms, 5), true))
        val post = {
            mockMvc.post("/api/tags") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"name": "Modismos"}"""
            }
        }

        post().andExpect {
            status { isCreated() }
            jsonPath("$.id") { value(idioms.id.value.toString()) }
            jsonPath("$.entryCount") { value(0) }
        }
        post().andExpect {
            status { isOk() }
            jsonPath("$.entryCount") { value(5) }
        }
    }

    @Test
    fun createTag_withBlankOrTooLongName_respondsBadRequest() {
        listOf("   ", "a".repeat(31)).forEach { name ->
            mockMvc
                .post("/api/tags") {
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"name": "$name"}"""
                }.andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun renameTag_respondsOkWithTheRenamedTag() {
        val renamed = tag("Articles", TagColor.LIME)
        every { renameTagUseCase.execute(RenameTagCommand(renamed.id.value, "Articles")) } returns
            TagUsage(renamed, 9)

        mockMvc
            .patch("/api/tags/${renamed.id.value}") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"name": "Articles"}"""
            }.andExpect {
                status { isOk() }
                jsonPath("$.name") { value("Articles") }
                jsonPath("$.color") { value("LIME") }
                jsonPath("$.entryCount") { value(9) }
            }
    }

    @Test
    fun deleteTag_respondsNoContent() {
        val id = UUID.randomUUID()
        every { deleteTagUseCase.execute(DeleteTagCommand(id)) } just runs

        mockMvc.delete("/api/tags/$id").andExpect { status { isNoContent() } }
    }

    @TestConfiguration
    class UseCases {
        @Bean
        fun listDeletedTagsUseCase(): ListDeletedTagsUseCase = mockk()

        @Bean
        fun createTagUseCase(): CreateTagUseCase = mockk()

        @Bean
        fun renameTagUseCase(): RenameTagUseCase = mockk()

        @Bean
        fun deleteTagUseCase(): DeleteTagUseCase = mockk()

        @Bean
        fun listTagsUseCase(): ListTagsUseCase = mockk()
    }
}
