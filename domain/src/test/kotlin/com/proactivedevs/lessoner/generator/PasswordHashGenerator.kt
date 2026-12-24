package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.user.PasswordHash
import org.instancio.Random

class PasswordHashGenerator : DomainGenerator<PasswordHash> {
    override fun targetClass(): Class<PasswordHash> = PasswordHash::class.java

    override fun generate(random: Random): PasswordHash = PasswordHash.of("\$2a\$10\$" + random.alphanumeric(53))
}
