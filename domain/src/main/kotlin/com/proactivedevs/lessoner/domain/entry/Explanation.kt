package com.proactivedevs.lessoner.domain.entry

data class Explanation private constructor(
    val value: String,
) {
    companion object {
        const val MAX_LENGTH = 2000

        fun of(raw: String): Explanation = requireNotNull(ofNullable(raw)) { "An explanation must not be blank" }

        fun ofNullable(raw: String?): Explanation? =
            raw
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.also { require(it.length <= MAX_LENGTH) { "An explanation has at most $MAX_LENGTH characters" } }
                ?.let(::Explanation)
    }
}
