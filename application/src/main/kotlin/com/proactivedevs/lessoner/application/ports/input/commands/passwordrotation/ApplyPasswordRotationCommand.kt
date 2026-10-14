package com.proactivedevs.lessoner.application.ports.input.commands.passwordrotation

import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId

data class ApplyPasswordRotationCommand(
    val ownerId: OwnerId,
    val fingerprint: PasswordFingerprint,
)
