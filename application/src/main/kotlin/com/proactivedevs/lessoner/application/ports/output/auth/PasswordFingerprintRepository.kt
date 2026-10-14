package com.proactivedevs.lessoner.application.ports.output.auth

import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId

interface PasswordFingerprintRepository {
    fun find(ownerId: OwnerId): PasswordFingerprint?

    fun save(
        ownerId: OwnerId,
        fingerprint: PasswordFingerprint,
    )
}
