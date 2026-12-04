package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.TagDb
import org.mapstruct.Mapper

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
abstract class TagMapper {
    private val valueObjectMapper = ValueObjectMapper()

    abstract fun toDb(tag: Tag): TagDb

    fun toDomain(db: TagDb): Tag =
        Tag.restore(
            id = this.valueObjectMapper.toTagId(db.id),
            ownerId = this.valueObjectMapper.toOwnerId(db.ownerId),
            name = this.valueObjectMapper.toTagName(db.name),
            color = db.color,
            createdAt = db.createdAt,
            deletedAt = db.deletedAt,
        )
}
