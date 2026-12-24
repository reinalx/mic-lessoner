package com.proactivedevs.lessoner.application.ports.input.commands.createuser

interface CreateUserUseCase {
    fun execute(command: CreateUserCommand)
}
