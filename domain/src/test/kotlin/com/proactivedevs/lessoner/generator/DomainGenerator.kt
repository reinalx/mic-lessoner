package com.proactivedevs.lessoner.generator

import org.instancio.generator.Generator

interface DomainGenerator<T> : Generator<T> {
    fun targetClass(): Class<T>
}
