package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry

interface EditEntryUseCase {
    fun execute(command: EditEntryCommand): TaggedEntry
}
