package com.proactivedevs.lessoner.auth

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated
import java.util.UUID

@Validated
@ConfigurationProperties("lessoner.auth")
data class AuthProperties(
    @field:NotBlank
    val username: String?,
    @field:NotBlank
    @field:Pattern(regexp = BCRYPT_HASH, message = "must be a bcrypt hash")
    val passwordHash: String?,
    @field:NotNull
    val ownerId: UUID?,
) {
    override fun toString(): String = "AuthProperties(username=$username, ownerId=$ownerId)"

    companion object {
        private const val BCRYPT_HASH = """^\$2[aby]\$\d{2}\$[./A-Za-z0-9]{53}$"""
    }
}
