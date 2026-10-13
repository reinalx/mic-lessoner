package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import org.instancio.Random

class PasswordFingerprintGenerator : DomainGenerator<PasswordFingerprint> {
    override fun targetClass(): Class<PasswordFingerprint> = PasswordFingerprint::class.java

    override fun generate(random: Random): PasswordFingerprint = PasswordFingerprint.of(random.alphanumeric(60))
}
