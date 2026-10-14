package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.auth.CredentialsVerifier
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.security.MessageDigest

@Component
class ConfiguredCredentialsVerifier(
    private val properties: AuthProperties,
    private val passwordEncoder: PasswordEncoder,
) : CredentialsVerifier {
    private val configuredUsername = Username.of(checkNotNull(this.properties.username))
    private val configuredPasswordHash = checkNotNull(this.properties.passwordHash)
    private val configuredOwnerId = OwnerId(checkNotNull(this.properties.ownerId))

    override fun verify(
        username: Username,
        password: String,
    ): OwnerId? {
        val passwordMatches = passwordMatches(password)
        val usernameMatches = usernameMatches(username)
        return this.configuredOwnerId.takeIf { passwordMatches && usernameMatches }
    }

    private fun usernameMatches(username: Username): Boolean =
        MessageDigest.isEqual(
            username.value.toByteArray(Charsets.UTF_8),
            this.configuredUsername.value.toByteArray(Charsets.UTF_8),
        )

    private fun passwordMatches(password: String): Boolean =
        try {
            this.passwordEncoder.matches(password, this.configuredPasswordHash)
        } catch (_: IllegalArgumentException) {
            false
        }
}
