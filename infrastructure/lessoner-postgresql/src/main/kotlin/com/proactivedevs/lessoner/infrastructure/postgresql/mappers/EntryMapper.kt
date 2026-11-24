package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.application.ports.output.entry.IdempotentEntry
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.EntryDb
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import org.mapstruct.MappingTarget

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
abstract class EntryMapper {
    private val valueObjectMapper = ValueObjectMapper()

    @Mapping(source = "entry.id", target = "id")
    @Mapping(source = "entry.ownerId", target = "ownerId")
    @Mapping(source = "entry.type", target = "type")
    @Mapping(source = "entry.originalText", target = "originalText")
    @Mapping(source = "entry.correctedText", target = "correctedText")
    @Mapping(source = "entry.explanation", target = "explanation")
    @Mapping(source = "entry.tagIds", target = "tagIds")
    @Mapping(source = "entry.classSessionId.value", target = "classSessionId")
    @Mapping(source = "entry.occurredAt", target = "occurredAt")
    @Mapping(source = "entry.createdAt", target = "createdAt")
    @Mapping(source = "entry.updatedAt", target = "updatedAt")
    @Mapping(source = "key", target = "idempotencyKey")
    @Mapping(source = "fingerprint", target = "requestFingerprint")
    @Mapping(target = "deletedAt", ignore = true)
    abstract fun toDb(
        entry: Entry,
        key: IdempotencyKey,
        fingerprint: RequestFingerprint,
    ): EntryDb

    @Mapping(target = "id", ignore = true)
    @Mapping(source = "classSessionId.value", target = "classSessionId")
    @Mapping(target = "ownerId", ignore = true)
    @Mapping(target = "occurredAt", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "idempotencyKey", ignore = true)
    @Mapping(target = "requestFingerprint", ignore = true)
    @Mapping(target = "deletedAt", ignore = true)
    abstract fun updateDb(
        entry: Entry,
        @MappingTarget db: EntryDb,
    )

    fun toDomain(db: EntryDb): Entry =
        Entry.restore(
            id = this.valueObjectMapper.toEntryId(db.id),
            ownerId = this.valueObjectMapper.toOwnerId(db.ownerId),
            type = db.type,
            originalText = this.valueObjectMapper.toEntryText(db.originalText),
            correctedText = this.valueObjectMapper.toEntryText(db.correctedText),
            explanation = this.valueObjectMapper.toExplanation(db.explanation),
            tagIds = db.tagIds.mapTo(mutableSetOf(), this.valueObjectMapper::toTagId),
            classSessionId = db.classSessionId?.let(this.valueObjectMapper::toClassSessionId),
            occurredAt = db.occurredAt,
            createdAt = db.createdAt,
            updatedAt = db.updatedAt,
        )

    fun toIdempotentEntry(db: EntryDb): IdempotentEntry =
        IdempotentEntry(this.toDomain(db), this.valueObjectMapper.toRequestFingerprint(db.requestFingerprint))
}
