package com.proactivedevs.lessoner.application.ports.output.auth

import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId

interface CredentialsVerifier {
    fun verify(
        username: Username,
        password: String,
    ): OwnerId?
}
