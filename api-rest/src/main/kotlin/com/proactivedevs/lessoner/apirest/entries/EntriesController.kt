package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apigenerator.openapi.api.EntriesApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EditEntryRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.RegisterEntryRequestDTO
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class EntriesController(
    private val registerEntryUseCase: RegisterEntryUseCase,
    private val editEntryUseCase: EditEntryUseCase,
    private val mapper: EntryRestMapper,
) : EntriesApi {
    override fun registerEntry(
        idempotencyKey: UUID,
        registerEntryRequestDTO: RegisterEntryRequestDTO,
    ): ResponseEntity<EntryDTO> {
        val registered =
            this.registerEntryUseCase.execute(
                this.mapper.toCommand(idempotencyKey, registerEntryRequestDTO),
            )
        val status = if (registered.replayed) HttpStatus.OK else HttpStatus.CREATED
        return ResponseEntity.status(status).body(this.mapper.toDto(registered.entry))
    }

    override fun editEntry(
        id: UUID,
        editEntryRequestDTO: EditEntryRequestDTO,
    ): ResponseEntity<EntryDTO> {
        val edited = this.editEntryUseCase.execute(this.mapper.toCommand(id, editEntryRequestDTO))
        return ResponseEntity.ok(this.mapper.toDto(edited))
    }
}
