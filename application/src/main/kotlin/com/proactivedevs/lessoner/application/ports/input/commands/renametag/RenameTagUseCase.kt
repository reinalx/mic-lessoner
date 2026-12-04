package com.proactivedevs.lessoner.application.ports.input.commands.renametag

import com.proactivedevs.lessoner.domain.tag.TagUsage

interface RenameTagUseCase {
    fun execute(command: RenameTagCommand): TagUsage
}
