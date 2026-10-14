package com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog

interface SeedInitialTagCatalogUseCase {
    fun execute(command: SeedInitialTagCatalogCommand)
}
