package com.proactivedevs.lessoner.apirest.tags

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagDTO
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import org.mapstruct.Mapper
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class TagRestMapper {
    abstract fun toDto(tag: Tag): TagDTO

    fun toValue(id: TagId): UUID = id.value

    fun toValue(name: TagName): String = name.value
}
