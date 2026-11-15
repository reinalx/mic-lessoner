package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EditEntryRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.RegisterEntryRequestDTO
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryCommand
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class EntryRestMapper {
    @Mapping(source = "key", target = "idempotencyKey")
    abstract fun toCommand(
        key: UUID,
        request: RegisterEntryRequestDTO,
    ): RegisterEntryCommand

    @Mapping(source = "id", target = "entryId")
    abstract fun toCommand(
        id: UUID,
        request: EditEntryRequestDTO,
    ): EditEntryCommand

    abstract fun toDto(entry: Entry): EntryDTO

    fun toIdempotencyKey(value: UUID): IdempotencyKey = IdempotencyKey(value)

    fun toValue(id: EntryId): UUID = id.value

    fun toValue(text: EntryText): String = text.value

    fun toValue(explanation: Explanation?): String? = explanation?.value

    fun toOffsetDateTime(instant: Instant): OffsetDateTime = instant.atOffset(ZoneOffset.UTC)
}
