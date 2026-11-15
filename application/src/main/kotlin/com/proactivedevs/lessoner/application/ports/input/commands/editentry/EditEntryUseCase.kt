package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.domain.entry.Entry

interface EditEntryUseCase {
    fun execute(command: EditEntryCommand): Entry
}
