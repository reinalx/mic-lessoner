package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionEntriesDTO
import com.proactivedevs.lessoner.apirest.entries.EntryRestMapper
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionEntries
import org.mapstruct.Mapper
import org.mapstruct.Mapping

@Mapper(componentModel = "spring", uses = [EntryRestMapper::class])
interface ClassSessionEntriesRestMapper {
    @Mapping(source = "entries", target = "propertyEntries")
    @Mapping(source = "counts.errors", target = "errorCount")
    @Mapping(source = "counts.improvements", target = "improvementCount")
    fun toDto(entries: ClassSessionEntries): ClassSessionEntriesDTO
}
