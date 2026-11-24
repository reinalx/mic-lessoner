package com.proactivedevs.lessoner.application.ports.input.commands.restoreentry

import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry

interface RestoreEntryUseCase {
    fun execute(command: RestoreEntryCommand): TaggedEntry
}
