package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.user.PasswordHasher
import com.proactivedevs.lessoner.domain.user.NewPassword
import com.proactivedevs.lessoner.domain.user.PasswordHash
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component

@Component
class BcryptPasswordHasher(
    private val passwordEncoder: PasswordEncoder,
) : PasswordHasher {
    override fun hash(password: NewPassword): PasswordHash =
        PasswordHash.of(this.passwordEncoder.encode(password.value))
}
