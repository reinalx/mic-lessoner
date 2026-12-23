package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ClassSessionAssignmentDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EditEntryRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDetailClassSessionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDetailDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryDetailReviewDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryHighlightDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryPageDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryTypeDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.RegisterEntryRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TagHighlightDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TextRangeDTO
import com.proactivedevs.lessoner.apirest.tags.TagRestMapper
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryCommand
import com.proactivedevs.lessoner.application.ports.output.entry.ClassSessionFilter
import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.readmodels.entry.EntryDetail
import com.proactivedevs.lessoner.application.readmodels.entry.EntryHighlight
import com.proactivedevs.lessoner.application.readmodels.entry.ListedEntry
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Mapper(componentModel = "spring", uses = [TagRestMapper::class])
abstract class EntryRestMapper {
    @Mapping(source = "key", target = "idempotencyKey")
    @Mapping(source = "request.tagIds", target = "tagIds", defaultExpression = "java(java.util.Set.of())")
    @Mapping(
        source = "request.type",
        target = "type",
        defaultExpression = "java(com.proactivedevs.lessoner.domain.entry.EntryType.ERROR)",
    )
    abstract fun toCommand(
        key: UUID,
        request: RegisterEntryRequestDTO,
    ): RegisterEntryCommand

    @Mapping(source = "id", target = "entryId")
    abstract fun toCommand(
        id: UUID,
        request: EditEntryRequestDTO,
    ): EditEntryCommand

    fun toDto(detail: EntryDetail): EntryDetailDTO =
        EntryDetailDTO(
            entry = this.toDto(detail.tagged),
            classSession = detail.classSession?.let(this::toClassSessionDto),
            review = detail.review?.let(this::toReviewDto),
        )

    private fun toReviewDto(memory: MemoryState) =
        EntryDetailReviewDTO(
            level = memory.level.value,
            mastered = memory.mastered,
            dueAt = this.toOffsetDateTime(memory.dueAt),
            masteredAt = memory.masteredAt?.let(this::toOffsetDateTime),
            correctAnswers = memory.hits,
            wrongAnswers = memory.lapses,
        )

    private fun toClassSessionDto(session: ClassSession) =
        EntryDetailClassSessionDTO(
            id = session.id.value,
            title = session.title?.value,
            note = session.note?.value,
            startedAt = this.toOffsetDateTime(session.startedAt),
            endedAt = session.endedAt?.let(this::toOffsetDateTime),
        )

    fun toDto(tagged: TaggedEntry): EntryDTO = this.toDto(tagged.entry, tagged.tags)

    fun toPageDto(
        page: SearchResult<ListedEntry>,
        withHighlights: Boolean,
    ): EntryPageDTO =
        EntryPageDTO(
            items = page.items.map { this.toDto(it.entry) },
            highlights = page.items.takeIf { withHighlights }?.map { toDto(requireNotNull(it.highlight)) },
            page = page.page,
            propertySize = page.size,
            totalElements = page.totalElements,
            totalPages = page.totalPages,
        )

    fun toFilters(
        pending: Boolean?,
        period: OccurrencePeriod?,
        type: EntryTypeDTO?,
        tagIds: List<UUID>,
        untagged: Boolean,
        classSession: String?,
        search: EntrySearch?,
    ): EntryFilters =
        EntryFilters(
            pending = pending,
            period = period,
            type = type?.let { EntryType.valueOf(it.value) },
            tagIds = tagIds.map(::TagId).toSet(),
            untagged = untagged,
            classSession = classSession?.let(::toClassSessionFilter),
            search = search,
        )

    private fun toDto(highlight: EntryHighlight): EntryHighlightDTO =
        EntryHighlightDTO(
            entryId = highlight.entryId.value,
            originalText = highlight.originalText.map(::toDto),
            correctedText = highlight.correctedText.map(::toDto),
            explanation = highlight.explanation.map(::toDto),
            tags = highlight.tags.map { TagHighlightDTO(it.tagId.value, it.ranges.map(::toDto)) },
        )

    private fun toDto(range: TextRange): TextRangeDTO = TextRangeDTO(range.start, range.end)

    private fun toClassSessionFilter(value: String): ClassSessionFilter =
        if (value == NO_CLASS_SESSION) {
            ClassSessionFilter.None
        } else {
            ClassSessionFilter.Of(ClassSessionId(UUID.fromString(value)))
        }

    @Mapping(source = "tags", target = "tags")
    protected abstract fun toDto(
        entry: Entry,
        tags: List<Tag>,
    ): EntryDTO

    fun toClassSessionRequest(assignment: ClassSessionAssignmentDTO?): ClassSessionRequest {
        if (assignment == null) return ClassSessionRequest.Unspecified
        val id = assignment.id ?: return ClassSessionRequest.NoClass
        return ClassSessionRequest.Of(ClassSessionId(id))
    }

    fun toIdempotencyKey(value: UUID): IdempotencyKey = IdempotencyKey(value)

    fun toValue(id: EntryId): UUID = id.value

    fun toValue(id: ClassSessionId?): UUID? = id?.value

    fun toValue(text: EntryText): String = text.value

    fun toValue(explanation: Explanation?): String? = explanation?.value

    fun toOffsetDateTime(instant: Instant): OffsetDateTime = instant.atOffset(ZoneOffset.UTC)

    private companion object {
        const val NO_CLASS_SESSION = "none"
    }
}
