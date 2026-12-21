package com.proactivedevs.lessoner.domain.practice.exercise

import java.util.Locale

private val APOSTROPHES = Regex("['’‘`´]")

internal fun normalizedWord(word: String): String = word.replace(APOSTROPHES, "'").lowercase(Locale.ROOT)

internal fun Char.isPunctuation(): Boolean =
    when (this.category) {
        CharCategory.CONNECTOR_PUNCTUATION,
        CharCategory.DASH_PUNCTUATION,
        CharCategory.START_PUNCTUATION,
        CharCategory.END_PUNCTUATION,
        CharCategory.INITIAL_QUOTE_PUNCTUATION,
        CharCategory.FINAL_QUOTE_PUNCTUATION,
        CharCategory.OTHER_PUNCTUATION,
        -> true
        else -> false
    }
