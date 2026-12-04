package com.proactivedevs.lessoner.application.ports.input.commands.deletetag

interface DeleteTagUseCase {
    fun execute(command: DeleteTagCommand)
}
