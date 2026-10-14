package com.proactivedevs.lessoner.domain.auth

data class Username private constructor(
    val value: String,
) {
    companion object {
        const val MAX_LENGTH = 100

        fun of(raw: String): Username =
            requireNotNull(ofOrNull(raw)) { "A username must have between 1 and $MAX_LENGTH characters" }

        fun ofOrNull(raw: String): Username? =
            raw
                .trim()
                .lowercase()
                .takeIf { it.isNotEmpty() && it.length <= MAX_LENGTH }
                ?.let(::Username)
    }
}
