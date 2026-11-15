package com.proactivedevs.lessoner.domain.entry

data class EntryText private constructor(
    val value: String,
) {
    companion object {
        const val MAX_LENGTH = 500

        fun of(raw: String): EntryText =
            raw
                .trim()
                .also {
                    require(
                        it.isNotEmpty() && it.length <= MAX_LENGTH,
                    ) { "A text must have between 1 and $MAX_LENGTH characters" }
                }.let(::EntryText)
    }
}
