package com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog

import java.util.UUID

data class SeedInitialTagCatalogCommand(
    val ownerId: UUID,
)
