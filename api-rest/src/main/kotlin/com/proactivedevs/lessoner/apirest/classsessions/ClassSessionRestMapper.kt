package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.StartClassSessionRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.UpdateClassSessionRequestDTO
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionCommand
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import org.mapstruct.Mapper
import java.util.UUID

@Mapper(componentModel = "spring", uses = [ClassSessionValueMapper::class])
interface ClassSessionRestMapper {
    fun toCommand(request: StartClassSessionRequestDTO): StartClassSessionCommand

    fun toCommand(
        id: UUID,
        request: UpdateClassSessionRequestDTO,
    ): UpdateClassSessionCommand

    fun toDto(session: ClassSession): ClassSessionDTO
}
