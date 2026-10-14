package com.proactivedevs.lessoner.domain.classsession

data class ClassSessionTitle private constructor(
    val value: String,
) {
    init {
        require(
            this.value.length <= MAX_LENGTH,
        ) { "A class session title cannot have more than $MAX_LENGTH characters" }
    }

    companion object {
        const val MAX_LENGTH = 120

        fun of(raw: String): ClassSessionTitle =
            requireNotNull(ofOrNull(raw)) { "A class session title cannot be blank" }

        fun ofOrNull(raw: String?): ClassSessionTitle? =
            raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::ClassSessionTitle)
    }
}
