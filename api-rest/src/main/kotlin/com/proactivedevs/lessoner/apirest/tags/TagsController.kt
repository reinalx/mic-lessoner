package com.proactivedevs.lessoner.apirest.tags

import com.proactivedevs.lessoner.apigenerator.openapi.api.TagsApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagNameRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagOverviewDTO
import com.proactivedevs.lessoner.application.ports.input.commands.createtag.CreateTagCommand
import com.proactivedevs.lessoner.application.ports.input.commands.createtag.CreateTagUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.deletetag.DeleteTagCommand
import com.proactivedevs.lessoner.application.ports.input.commands.deletetag.DeleteTagUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.renametag.RenameTagCommand
import com.proactivedevs.lessoner.application.ports.input.commands.renametag.RenameTagUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags.ListDeletedTagsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags.ListDeletedTagsUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class TagsController(
    private val listTagsUseCase: ListTagsUseCase,
    private val listDeletedTagsUseCase: ListDeletedTagsUseCase,
    private val createTagUseCase: CreateTagUseCase,
    private val renameTagUseCase: RenameTagUseCase,
    private val deleteTagUseCase: DeleteTagUseCase,
    private val mapper: TagRestMapper,
) : TagsApi {
    override fun listTags(): ResponseEntity<List<TagOverviewDTO>> =
        ResponseEntity.ok(this.listTagsUseCase.execute(ListTagsQuery).map(this.mapper::toOverview))

    override fun listDeletedTags(): ResponseEntity<List<TagOverviewDTO>> =
        ResponseEntity.ok(this.listDeletedTagsUseCase.execute(ListDeletedTagsQuery).map(this.mapper::toOverview))

    override fun createTag(tagNameRequestDTO: TagNameRequestDTO): ResponseEntity<TagOverviewDTO> {
        val creation = this.createTagUseCase.execute(CreateTagCommand(tagNameRequestDTO.name))
        val status = if (creation.recovered) HttpStatus.OK else HttpStatus.CREATED
        return ResponseEntity.status(status).body(this.mapper.toOverview(creation.usage))
    }

    override fun renameTag(
        tagId: UUID,
        tagNameRequestDTO: TagNameRequestDTO,
    ): ResponseEntity<TagOverviewDTO> {
        val renamed = this.renameTagUseCase.execute(RenameTagCommand(tagId, tagNameRequestDTO.name))
        return ResponseEntity.ok(this.mapper.toOverview(renamed))
    }

    override fun deleteTag(tagId: UUID): ResponseEntity<Unit> {
        this.deleteTagUseCase.execute(DeleteTagCommand(tagId))
        return ResponseEntity.noContent().build()
    }
}
