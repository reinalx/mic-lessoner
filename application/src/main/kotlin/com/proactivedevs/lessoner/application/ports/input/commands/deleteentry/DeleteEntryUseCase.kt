package com.proactivedevs.lessoner.application.ports.input.commands.deleteentry

interface DeleteEntryUseCase {
    fun execute(command: DeleteEntryCommand)
}
