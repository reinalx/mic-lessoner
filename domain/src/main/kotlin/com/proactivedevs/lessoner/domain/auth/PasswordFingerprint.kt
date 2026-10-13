package com.proactivedevs.lessoner.domain.auth

import java.security.MessageDigest

class PasswordFingerprint private constructor(
    val value: String,
) {
    override fun equals(other: Any?): Boolean = other is PasswordFingerprint && other.value == this.value

    override fun hashCode(): Int = this.value.hashCode()

    override fun toString(): String = "PasswordFingerprint($value)"

    companion object {
        private val HEX_SHA_256 = Regex("[0-9a-f]{64}")

        fun of(passwordHash: String): PasswordFingerprint =
            MessageDigest
                .getInstance("SHA-256")
                .digest(passwordHash.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .let(::PasswordFingerprint)

        fun restore(value: String): PasswordFingerprint {
            require(HEX_SHA_256.matches(value)) { "A password fingerprint is 64 hexadecimal characters" }
            return PasswordFingerprint(value)
        }
    }
}
