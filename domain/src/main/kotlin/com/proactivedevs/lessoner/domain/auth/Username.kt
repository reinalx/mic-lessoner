package com.proactivedevs.lessoner.domain.auth

class Username private constructor(
    val value: String,
) {
    override fun equals(other: Any?): Boolean = other is Username && other.value == this.value

    override fun hashCode(): Int = this.value.hashCode()

    override fun toString(): String = "Username($value)"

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
