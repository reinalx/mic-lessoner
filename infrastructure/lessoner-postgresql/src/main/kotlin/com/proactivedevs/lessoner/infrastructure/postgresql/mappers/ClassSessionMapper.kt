package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ClassSessionDb
import org.mapstruct.Mapper

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
interface ClassSessionMapper {
    fun toDb(session: ClassSession): ClassSessionDb

    fun toDomain(db: ClassSessionDb): ClassSession
}
