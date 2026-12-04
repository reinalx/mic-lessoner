package com.proactivedevs.lessoner.application.ports.input.commands.deletetag

import java.util.UUID

data class DeleteTagCommand(
    val tagId: UUID,
)
