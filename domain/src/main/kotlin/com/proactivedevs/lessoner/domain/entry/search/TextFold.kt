package com.proactivedevs.lessoner.domain.entry.search

import java.text.Normalizer
import java.util.Locale

class TextFold private constructor(
    val folded: String,
    private val originalStarts: IntArray,
    private val originalEnds: IntArray,
) {
    fun originalRange(
        start: Int,
        end: Int,
    ): TextRange = TextRange(this.originalStarts[start], this.originalEnds[end - 1])

    companion object {
        private val MARKS = Regex("\\p{M}+")

        // PostgreSQL unaccent rewrites these, but NFD does not decompose them
        private val UNACCENT_EXTRAS =
            mapOf(
                'ß' to "ss",
                'æ' to "ae",
                'œ' to "oe",
                'ø' to "o",
                'ł' to "l",
                'đ' to "d",
                'ð' to "d",
                'þ' to "th",
                'ħ' to "h",
                'ı' to "i",
                '‘' to "'",
                '’' to "'",
                '‛' to "'",
                '′' to "'",
                '“' to "\"",
                '”' to "\"",
                '‟' to "\"",
                '″' to "\"",
                '«' to "<<",
                '»' to ">>",
                '‐' to "-",
                '‑' to "-",
                '‒' to "-",
                '–' to "-",
                '—' to "-",
                '―' to "-",
                '­' to "-",
                '…' to "...",
                '¡' to "!",
                '¿' to "?",
            )

        fun of(text: String): TextFold {
            val folded = StringBuilder(text.length)
            val starts = ArrayList<Int>(text.length)
            val ends = ArrayList<Int>(text.length)
            var index = 0
            while (index < text.length) {
                val codePoint = text.codePointAt(index)
                val next = index + Character.charCount(codePoint)
                foldCodePoint(codePoint).forEach {
                    folded.append(it)
                    starts += index
                    ends += next
                }
                index = next
            }
            return TextFold(folded.toString(), starts.toIntArray(), ends.toIntArray())
        }

        private fun foldCodePoint(codePoint: Int): String {
            val lowered = stripMarks(stripMarks(String(Character.toChars(codePoint))).lowercase(Locale.ROOT))
            return lowered.map { UNACCENT_EXTRAS[it] ?: it.toString() }.joinToString("")
        }

        private fun stripMarks(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFD).replace(MARKS, "")
    }
}
