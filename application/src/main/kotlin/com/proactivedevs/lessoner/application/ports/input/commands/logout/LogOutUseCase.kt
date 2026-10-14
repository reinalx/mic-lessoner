package com.proactivedevs.lessoner.application.ports.input.commands.logout

interface LogOutUseCase {
    fun execute(command: LogOutCommand)
}
