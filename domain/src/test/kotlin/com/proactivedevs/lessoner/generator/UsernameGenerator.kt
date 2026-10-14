package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.auth.Username
import org.instancio.Random

class UsernameGenerator : DomainGenerator<Username> {
    override fun targetClass(): Class<Username> = Username::class.java

    override fun generate(random: Random): Username = Username.of(random.lowerCaseAlphabetic(random.intRange(1, 20)))
}
