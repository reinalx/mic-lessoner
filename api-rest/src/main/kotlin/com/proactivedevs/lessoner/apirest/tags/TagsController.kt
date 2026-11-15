package com.proactivedevs.lessoner.apirest.tags

import com.proactivedevs.lessoner.apigenerator.openapi.api.TagsApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagDTO
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listtags.ListTagsUseCase
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class TagsController(
    private val listTagsUseCase: ListTagsUseCase,
    private val mapper: TagRestMapper,
) : TagsApi {
    override fun listTags(): ResponseEntity<List<TagDTO>> =
        ResponseEntity.ok(this.listTagsUseCase.execute(ListTagsQuery).map(this.mapper::toDto))
}
