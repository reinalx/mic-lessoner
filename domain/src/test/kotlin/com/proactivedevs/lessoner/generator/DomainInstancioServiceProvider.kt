package com.proactivedevs.lessoner.generator

import org.instancio.generator.Generator
import org.instancio.spi.InstancioServiceProvider

class DomainInstancioServiceProvider : InstancioServiceProvider {
    private val generators: Map<Class<*>, Generator<*>> =
        listOf<DomainGenerator<*>>(
            UsernameGenerator(),
            PasswordHashGenerator(),
            NewPasswordGenerator(),
            EntryTextGenerator(),
            ExplanationGenerator(),
            RequestFingerprintGenerator(),
            TagNameGenerator(),
            ClassSessionTitleGenerator(),
            ClassSessionNoteGenerator(),
            DateRangeGenerator(),
            ReviewLevelGenerator(),
        ).associateBy { it.targetClass() }

    override fun getGeneratorProvider(): InstancioServiceProvider.GeneratorProvider =
        InstancioServiceProvider.GeneratorProvider { node, _ -> this.generators[node.targetClass] }
}
