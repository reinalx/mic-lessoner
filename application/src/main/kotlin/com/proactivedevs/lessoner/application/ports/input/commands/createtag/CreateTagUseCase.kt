package com.proactivedevs.lessoner.application.ports.input.commands.createtag

interface CreateTagUseCase {
    fun execute(command: CreateTagCommand): TagCreation
}
