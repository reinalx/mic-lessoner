package com.proactivedevs.lessoner.generator

import org.instancio.generator.Generator
import org.instancio.spi.InstancioServiceProvider

/**
 * Registers the domain generators so Instancio builds valid value objects in every test.
 * Add a [DomainGenerator] here for each value object with invariants.
 */
class DomainInstancioServiceProvider : InstancioServiceProvider {
    private val generators: Map<Class<*>, Generator<*>> =
        listOf<DomainGenerator<*>>().associateBy { it.targetClass() }

    override fun getGeneratorProvider(): InstancioServiceProvider.GeneratorProvider =
        InstancioServiceProvider.GeneratorProvider { node, _ -> this.generators[node.targetClass] }
}
