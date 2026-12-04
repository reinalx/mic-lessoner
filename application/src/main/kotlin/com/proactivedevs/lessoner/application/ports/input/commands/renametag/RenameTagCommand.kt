package com.proactivedevs.lessoner.application.ports.input.commands.renametag

import java.util.UUID

data class RenameTagCommand(
    val tagId: UUID,
    val name: String,
)
