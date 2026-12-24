package com.proactivedevs.lessoner.application.ports.input.commands.reactivateuser

interface ReactivateUserUseCase {
    fun execute(command: ReactivateUserCommand)
}
