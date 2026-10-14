package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.entry.EntryText
import org.instancio.Random

class EntryTextGenerator : DomainGenerator<EntryText> {
    override fun targetClass(): Class<EntryText> = EntryText::class.java

    override fun generate(random: Random): EntryText = EntryText.of(random.lowerCaseAlphabetic(random.intRange(1, 100)))
}
