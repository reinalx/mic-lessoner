package com.proactivedevs.lessoner.tags

import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogCommand
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogUseCase
import com.proactivedevs.lessoner.auth.AuthProperties
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component

@Component
class InitialTagCatalogRunner(
    private val seedInitialTagCatalogUseCase: SeedInitialTagCatalogUseCase,
    private val properties: AuthProperties,
) : ApplicationRunner {
    override fun run(args: ApplicationArguments) {
        this.seedInitialTagCatalogUseCase.execute(
            SeedInitialTagCatalogCommand(checkNotNull(this.properties.ownerId)),
        )
    }
}
