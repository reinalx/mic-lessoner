package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apigenerator.openapi.api.EntriesApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EditEntryRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDetailDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryPageDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryTypeDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PendingEntryCountDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.RegisterEntryRequestDTO
import com.proactivedevs.lessoner.apirest.errors.InvalidRequestParameterException
import com.proactivedevs.lessoner.apirest.parameters.regionZone
import com.proactivedevs.lessoner.application.ports.input.commands.deleteentry.DeleteEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.deleteentry.DeleteEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.restoreentry.RestoreEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.restoreentry.RestoreEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries.CountPendingEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries.CountPendingEntriesUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getentry.GetEntryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getentry.GetEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listentries.ListEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listentries.ListEntriesUseCase
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.util.UUID

@RestController
class EntriesController(
    private val registerEntryUseCase: RegisterEntryUseCase,
    private val editEntryUseCase: EditEntryUseCase,
    private val deleteEntryUseCase: DeleteEntryUseCase,
    private val restoreEntryUseCase: RestoreEntryUseCase,
    private val getEntryUseCase: GetEntryUseCase,
    private val listEntriesUseCase: ListEntriesUseCase,
    private val countPendingEntriesUseCase: CountPendingEntriesUseCase,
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

    override fun listEntries(
        page: Int,
        size: Int,
        pending: Boolean?,
        occurredFrom: LocalDate?,
        occurredTo: LocalDate?,
        timeZone: String?,
        type: EntryTypeDTO?,
        tagId: List<UUID>?,
        untagged: Boolean?,
        classSession: String?,
        q: String?,
    ): ResponseEntity<EntryPageDTO> {
        val period = occurrencePeriod(occurredFrom, occurredTo, timeZone)
        val search = q?.let { EntrySearch.ofOrNull(it) ?: throw InvalidRequestParameterException(SEARCH) }
        val filters =
            this.mapper.toFilters(pending, period, type, tagId.orEmpty(), untagged == true, classSession, search)
        val query = ListEntriesQuery(filters, page, size)
        val found = this.listEntriesUseCase.execute(query)
        return ResponseEntity.ok(this.mapper.toPageDto(found, withHighlights = search != null))
    }

    override fun countPendingEntries(): ResponseEntity<PendingEntryCountDTO> =
        ResponseEntity.ok(PendingEntryCountDTO(this.countPendingEntriesUseCase.execute(CountPendingEntriesQuery)))

    override fun editEntry(
        id: UUID,
        editEntryRequestDTO: EditEntryRequestDTO,
    ): ResponseEntity<EntryDTO> {
        val edited = this.editEntryUseCase.execute(this.mapper.toCommand(id, editEntryRequestDTO))
        return ResponseEntity.ok(this.mapper.toDto(edited))
    }

    override fun deleteEntry(id: UUID): ResponseEntity<Unit> {
        this.deleteEntryUseCase.execute(DeleteEntryCommand(id))
        return ResponseEntity.noContent().build()
    }

    override fun restoreEntry(id: UUID): ResponseEntity<EntryDTO> {
        val restored = this.restoreEntryUseCase.execute(RestoreEntryCommand(id))
        return ResponseEntity.ok(this.mapper.toDto(restored))
    }

    override fun getEntry(id: UUID): ResponseEntity<EntryDetailDTO> =
        ResponseEntity.ok(this.mapper.toDto(this.getEntryUseCase.execute(GetEntryQuery(id))))

    private fun occurrencePeriod(
        from: LocalDate?,
        to: LocalDate?,
        timeZone: String?,
    ): OccurrencePeriod? {
        if (from == null && to == null) return null
        val zone = regionZone(timeZone)
        if (from != null && to != null && to < from) throw InvalidRequestParameterException(OCCURRED_TO)
        return OccurrencePeriod.of(from, to, zone)
    }

    private companion object {
        const val OCCURRED_TO = "occurredTo"
        const val SEARCH = "q"
    }
}
