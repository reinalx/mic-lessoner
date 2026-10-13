package com.proactivedevs.lessoner.application.ports.input.commands.passwordrotation

interface ApplyPasswordRotationUseCase {
    fun execute(command: ApplyPasswordRotationCommand)
}
