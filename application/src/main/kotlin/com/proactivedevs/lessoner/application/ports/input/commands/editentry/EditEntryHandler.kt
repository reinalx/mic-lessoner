package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryEdit
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.ExplanationEdit
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class EditEntryHandler(
    private val entryRepository: EntryRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : EditEntryUseCase {
    @Transactional
    override fun execute(command: EditEntryCommand): Entry {
        val ownerId = this.currentOwner.get()
        val entry =
            this.entryRepository.findForUpdate(ownerId, EntryId(command.entryId))
                ?: throw FunctionalException(ErrorCode.ENTRY_NOT_FOUND)

        val edited = entry.edit(toEdit(command), this.clock.instant())
        if (edited != entry) this.entryRepository.update(edited)
        return edited
    }

    private fun toEdit(command: EditEntryCommand) =
        EntryEdit(
            originalText = command.originalText?.let(EntryText::of),
            correctedText = command.correctedText?.let(EntryText::of),
            explanation =
                command.explanation
                    ?.let { ExplanationEdit.Replace(Explanation.ofNullable(it)) }
                    ?: ExplanationEdit.Keep,
        )
}
