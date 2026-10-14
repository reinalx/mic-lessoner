package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

interface RegisterEntryUseCase {
    fun execute(command: RegisterEntryCommand): RegisteredEntry
}
