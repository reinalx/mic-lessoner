package com.proactivedevs.lessoner.apirest.tags

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagOverviewDTO
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class TagRestMapper {
    abstract fun toDto(tag: Tag): TagDTO

    @Mapping(target = "id", source = "tag.id")
    @Mapping(target = "name", source = "tag.name")
    @Mapping(target = "color", source = "tag.color")
    @Mapping(target = "entryCount", source = "entries")
    abstract fun toOverview(usage: TagUsage): TagOverviewDTO

    fun toValue(id: TagId): UUID = id.value

    fun toValue(name: TagName): String = name.value
}
