package com.proactivedevs.lessoner.domain.idempotency

import java.security.MessageDigest

data class RequestFingerprint private constructor(
    val value: String,
) {
    companion object {
        private const val NULL_MARK = "-"
        private val HEX_SHA_256 = Regex("[0-9a-f]{64}")

        fun of(vararg parts: String?): RequestFingerprint =
            parts
                .joinToString("") { it?.let { part -> "${part.length}:$part" } ?: NULL_MARK }
                .let { MessageDigest.getInstance("SHA-256").digest(it.toByteArray(Charsets.UTF_8)) }
                .joinToString("") { "%02x".format(it) }
                .let(::RequestFingerprint)

        fun restore(value: String): RequestFingerprint {
            require(HEX_SHA_256.matches(value)) { "A request fingerprint is 64 hexadecimal characters" }
            return RequestFingerprint(value)
        }
    }
}
