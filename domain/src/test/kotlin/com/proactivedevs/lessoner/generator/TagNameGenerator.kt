package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.tag.TagName
import org.instancio.Random

class TagNameGenerator : DomainGenerator<TagName> {
    override fun targetClass(): Class<TagName> = TagName::class.java

    override fun generate(random: Random): TagName =
        TagName.of(random.lowerCaseAlphabetic(random.intRange(1, TagName.MAX_LENGTH)))
}
