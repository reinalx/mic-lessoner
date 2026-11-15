package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import org.instancio.Random

class RequestFingerprintGenerator : DomainGenerator<RequestFingerprint> {
    override fun targetClass(): Class<RequestFingerprint> = RequestFingerprint::class.java

    override fun generate(random: Random): RequestFingerprint = RequestFingerprint.of(random.alphanumeric(40))
}
