package com.proactivedevs.lessoner.domain.tag

data class TagName private constructor(
    val value: String,
) {
    companion object {
        const val MAX_LENGTH = 40

        fun of(raw: String): TagName =
            raw
                .trim()
                .also {
                    require(
                        it.isNotEmpty() && it.length <= MAX_LENGTH,
                    ) { "A tag name must have between 1 and $MAX_LENGTH characters" }
                }.let(::TagName)
    }
}
