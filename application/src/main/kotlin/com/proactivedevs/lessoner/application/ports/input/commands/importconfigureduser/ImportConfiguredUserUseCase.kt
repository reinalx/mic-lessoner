package com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser

interface ImportConfiguredUserUseCase {
    fun execute(command: ImportConfiguredUserCommand)
}
