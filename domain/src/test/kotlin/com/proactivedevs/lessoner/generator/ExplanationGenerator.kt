package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.entry.Explanation
import org.instancio.Random

class ExplanationGenerator : DomainGenerator<Explanation> {
    override fun targetClass(): Class<Explanation> = Explanation::class.java

    override fun generate(random: Random): Explanation =
        Explanation.of(random.lowerCaseAlphabetic(random.intRange(1, 200)))
}
