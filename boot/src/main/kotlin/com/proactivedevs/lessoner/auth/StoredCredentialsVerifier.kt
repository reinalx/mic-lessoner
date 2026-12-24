package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.auth.CredentialsVerifier
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class StoredCredentialsVerifier(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
) : CredentialsVerifier {
    // Checked when there is no usable user, so that the response takes as long as with a wrong password.
    private val decoyHash = this.passwordEncoder.encode(UUID.randomUUID().toString())

    override fun verify(
        username: Username,
        password: String,
    ): OwnerId? {
        val user = this.userRepository.find(username)?.takeIf { it.active }
        val passwordMatches = passwordMatches(password, user?.passwordHash?.value ?: this.decoyHash)
        return user?.ownerId?.takeIf { passwordMatches }
    }

    private fun passwordMatches(
        password: String,
        hash: String,
    ): Boolean =
        try {
            this.passwordEncoder.matches(password, hash)
        } catch (_: IllegalArgumentException) {
            false
        }
}
