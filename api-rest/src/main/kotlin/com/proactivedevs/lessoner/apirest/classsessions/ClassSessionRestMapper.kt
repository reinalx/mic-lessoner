package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionMonthDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionOverviewDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionPageDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionSummaryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.StartClassSessionRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagCountDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.UpdateClassSessionRequestDTO
import com.proactivedevs.lessoner.apirest.tags.TagRestMapper
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionCommand
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionList
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionMonthCount
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionOverview
import com.proactivedevs.lessoner.domain.classsession.ClassSessionSummary
import com.proactivedevs.lessoner.domain.tag.TagUsage
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.util.UUID

@Mapper(componentModel = "spring", uses = [ClassSessionValueMapper::class, TagRestMapper::class])
interface ClassSessionRestMapper {
    fun toCommand(request: StartClassSessionRequestDTO): StartClassSessionCommand

    fun toCommand(
        id: UUID,
        request: UpdateClassSessionRequestDTO,
    ): UpdateClassSessionCommand

    fun toDto(session: ClassSession): ClassSessionDTO

    @Mapping(source = "counts.errors", target = "errorCount")
    @Mapping(source = "counts.improvements", target = "improvementCount")
    fun toDto(summary: ClassSessionSummary): ClassSessionSummaryDTO

    @Mapping(source = "page.items", target = "items")
    @Mapping(source = "page.page", target = "page")
    @Mapping(source = "page.size", target = "propertySize")
    @Mapping(source = "page.totalElements", target = "totalElements")
    @Mapping(source = "page.totalPages", target = "totalPages")
    fun toDto(list: ClassSessionList): ClassSessionPageDTO

    @Mapping(source = "stats.counts.errors", target = "errorCount")
    @Mapping(source = "stats.counts.improvements", target = "improvementCount")
    @Mapping(source = "stats.entryCount", target = "entryCount")
    @Mapping(source = "stats.pendingCount", target = "pendingCount")
    fun toDto(overview: ClassSessionOverview): ClassSessionOverviewDTO

    fun toDto(count: ClassSessionMonthCount): ClassSessionMonthDTO

    @Mapping(source = "entries", target = "count")
    fun toDto(usage: TagUsage): TagCountDTO
}
