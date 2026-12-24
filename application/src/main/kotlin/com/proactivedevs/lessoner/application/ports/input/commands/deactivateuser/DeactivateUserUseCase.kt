package com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser

interface DeactivateUserUseCase {
    fun execute(command: DeactivateUserCommand)
}
