package com.proactivedevs.lessoner.domain.classsession

data class ClassSessionNote private constructor(
    val value: String,
) {
    init {
        require(this.value.length <= MAX_LENGTH) { "A class session note cannot have more than $MAX_LENGTH characters" }
    }

    companion object {
        const val MAX_LENGTH = 1000

        fun of(raw: String): ClassSessionNote = requireNotNull(ofOrNull(raw)) { "A class session note cannot be blank" }

        fun ofOrNull(raw: String?): ClassSessionNote? = raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::ClassSessionNote)
    }
}
