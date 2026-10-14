package com.proactivedevs.lessoner.application.ports.input.commands.login

interface LogInUseCase {
    fun execute(command: LogInCommand)
}
