package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import org.instancio.Random

class ReviewLevelGenerator : DomainGenerator<ReviewLevel> {
    override fun targetClass(): Class<ReviewLevel> = ReviewLevel::class.java

    override fun generate(random: Random): ReviewLevel = ReviewLevel(random.intRange(1, 5))
}
