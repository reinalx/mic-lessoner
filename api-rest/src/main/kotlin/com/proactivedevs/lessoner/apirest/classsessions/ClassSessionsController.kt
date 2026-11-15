package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.apigenerator.openapi.api.ClassSessionsApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionEntriesDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.StartClassSessionRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.UpdateClassSessionRequestDTO
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession.GetActiveClassSessionQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession.GetActiveClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries.ListClassSessionEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries.ListClassSessionEntriesUseCase
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.support.ServletUriComponentsBuilder
import java.util.UUID

@RestController
class ClassSessionsController(
    private val startClassSessionUseCase: StartClassSessionUseCase,
    private val updateClassSessionUseCase: UpdateClassSessionUseCase,
    private val getActiveClassSessionUseCase: GetActiveClassSessionUseCase,
    private val listClassSessionEntriesUseCase: ListClassSessionEntriesUseCase,
    private val mapper: ClassSessionRestMapper,
    private val entriesMapper: ClassSessionEntriesRestMapper,
) : ClassSessionsApi {
    override fun startClassSession(
        startClassSessionRequestDTO: StartClassSessionRequestDTO,
    ): ResponseEntity<ClassSessionDTO> {
        val started = this.startClassSessionUseCase.execute(this.mapper.toCommand(startClassSessionRequestDTO))
        val location =
            ServletUriComponentsBuilder
                .fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(started.id.value)
                .toUri()
        return ResponseEntity.created(location).body(this.mapper.toDto(started))
    }

    override fun getActiveClassSession(): ResponseEntity<ClassSessionDTO> =
        this.getActiveClassSessionUseCase.execute(GetActiveClassSessionQuery)?.let {
            ResponseEntity.ok(this.mapper.toDto(it))
        } ?: ResponseEntity.noContent().build()

    override fun listClassSessionEntries(id: UUID): ResponseEntity<ClassSessionEntriesDTO> =
        ResponseEntity.ok(
            this.entriesMapper.toDto(this.listClassSessionEntriesUseCase.execute(ListClassSessionEntriesQuery(id))),
        )

    override fun updateClassSession(
        id: UUID,
        updateClassSessionRequestDTO: UpdateClassSessionRequestDTO,
    ): ResponseEntity<ClassSessionDTO> {
        val updated = this.updateClassSessionUseCase.execute(this.mapper.toCommand(id, updateClassSessionRequestDTO))
        return ResponseEntity.ok(this.mapper.toDto(updated))
    }
}
