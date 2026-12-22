package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.practice.PracticeInvalidation
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.entry.ClassSessionChange
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryEdit
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.ExplanationEdit
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class EditEntryHandler(
    private val entryRepository: EntryRepository,
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val taggedEntries: TaggedEntries,
    private val practiceInvalidation: PracticeInvalidation,
    private val clock: Clock,
) : EditEntryUseCase {
    @Transactional
    override fun execute(command: EditEntryCommand): TaggedEntry {
        val ownerId = this.currentOwner.get()
        val classSession = command.classSession.toChange()
        val move = classSession as? ClassSessionChange.MoveTo
        move?.let { this.classSessionRepository.lockOwner(ownerId) }
        if (command.originalText != null || command.correctedText != null) this.practiceInvalidation.lock(ownerId)
        val entry =
            this.entryRepository.findForUpdate(ownerId, EntryId(command.entryId))
                ?: throw FunctionalException(ErrorCode.ENTRY_NOT_FOUND)
        move?.let { this.ensureCanMove(ownerId, entry, it) }

        val tagIds = command.tagIds?.mapTo(mutableSetOf(), ::TagId)
        val tags = tagIds?.let { this.taggedEntries.assignable(ownerId, it, kept = entry.tagIds) }

        val edited = entry.edit(toEdit(command, tagIds, classSession), this.clock.instant())
        if (edited != entry) this.entryRepository.update(edited)
        if (edited.originalText != entry.originalText || edited.correctedText != entry.correctedText) {
            this.practiceInvalidation.forget(ownerId, entry.id)
        }
        return tags?.let { TaggedEntry(edited, it) } ?: this.taggedEntries.of(ownerId, edited)
    }

    private fun ensureCanMove(
        ownerId: OwnerId,
        entry: Entry,
        move: ClassSessionChange.MoveTo,
    ) {
        if (move.id == entry.classSessionId) return
        entry.ensureClassChangeAllowed(move.id, this.classSessionRepository.findActive(ownerId))
        move.id?.let { target ->
            this.classSessionRepository.findById(ownerId, target)
                ?: throw FunctionalException(ErrorCode.CLASS_SESSION_NOT_FOUND)
        }
    }

    private fun toEdit(
        command: EditEntryCommand,
        tagIds: Set<TagId>?,
        classSession: ClassSessionChange,
    ) = EntryEdit(
        originalText = command.originalText?.let(EntryText::of),
        correctedText = command.correctedText?.let(EntryText::of),
        explanation =
            command.explanation
                ?.let { ExplanationEdit.Replace(Explanation.ofNullable(it)) }
                ?: ExplanationEdit.Keep,
        tagIds = tagIds,
        classSession = classSession,
        type = command.type,
    )
}
