package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.entry.EntryEdit
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.ExplanationEdit
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.tag.TagId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class EditEntryHandler(
    private val entryRepository: EntryRepository,
    private val currentOwner: CurrentOwner,
    private val taggedEntries: TaggedEntries,
    private val clock: Clock,
) : EditEntryUseCase {
    @Transactional
    override fun execute(command: EditEntryCommand): TaggedEntry {
        val ownerId = this.currentOwner.get()
        val entry =
            this.entryRepository.findForUpdate(ownerId, EntryId(command.entryId))
                ?: throw FunctionalException(ErrorCode.ENTRY_NOT_FOUND)

        val tagIds = command.tagIds?.mapTo(mutableSetOf(), ::TagId)
        val tags = tagIds?.let { this.taggedEntries.tagsOf(ownerId, it) }

        val edited = entry.edit(toEdit(command, tagIds), this.clock.instant())
        if (edited != entry) this.entryRepository.update(edited)
        return tags?.let { TaggedEntry(edited, it) } ?: this.taggedEntries.of(ownerId, edited)
    }

    private fun toEdit(
        command: EditEntryCommand,
        tagIds: Set<TagId>?,
    ) = EntryEdit(
        originalText = command.originalText?.let(EntryText::of),
        correctedText = command.correctedText?.let(EntryText::of),
        explanation =
            command.explanation
                ?.let { ExplanationEdit.Replace(Explanation.ofNullable(it)) }
                ?: ExplanationEdit.Keep,
        tagIds = tagIds,
    )
}
