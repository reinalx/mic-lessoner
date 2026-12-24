package com.proactivedevs.lessoner.domain.user

data class PasswordHash private constructor(
    val value: String,
) {
    override fun toString(): String = "PasswordHash"

    companion object {
        private val BCRYPT_HASH = Regex("""^\$2[aby]\$\d{2}\$[./A-Za-z0-9]{53}$""")

        fun of(raw: String): PasswordHash = requireNotNull(ofOrNull(raw)) { "A password hash must be a bcrypt hash" }

        fun ofOrNull(raw: String): PasswordHash? = raw.takeIf(BCRYPT_HASH::matches)?.let(::PasswordHash)
    }
}
