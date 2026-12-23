package com.proactivedevs.lessoner.domain.practice.exercise

import com.proactivedevs.lessoner.domain.entry.search.TextRange

data class ChangedPart(
    val removed: String,
    val added: String,
    val removedWords: Int,
    val addedWords: Int,
    val addedRange: TextRange?,
)

private class Word(
    val key: String,
    val start: Int,
    val end: Int,
)

data class SentenceDiff(
    val parts: List<ChangedPart>,
    val originalWords: Int,
    val correctedWords: Int,
) {
    val addedRanges: List<TextRange> get() = this.parts.mapNotNull { it.addedRange }

    companion object {
        private val TOKEN = Regex("\\S+")

        fun of(
            original: String,
            corrected: String,
        ): SentenceDiff {
            val before = words(original)
            val after = words(corrected)
            val parts = ArrayList<ChangedPart>()
            var removedFrom = 0
            var addedFrom = 0
            (commonWords(before, after) + (before.size to after.size)).forEach { (i, j) ->
                if (i > removedFrom || j > addedFrom) {
                    parts += part(original, before.subList(removedFrom, i), corrected, after.subList(addedFrom, j))
                }
                removedFrom = i + 1
                addedFrom = j + 1
            }
            return SentenceDiff(parts, before.size, after.size)
        }

        private fun words(text: String): List<Word> =
            TOKEN
                .findAll(text)
                .mapNotNull { token ->
                    val first = token.value.indexOfFirst { !it.isPunctuation() }
                    if (first < 0) return@mapNotNull null
                    val last = token.value.indexOfLast { !it.isPunctuation() }
                    val start = token.range.first + first
                    val end = token.range.first + last + 1
                    Word(normalizedWord(text.substring(start, end)), start, end)
                }.toList()

        private fun commonWords(
            before: List<Word>,
            after: List<Word>,
        ): List<Pair<Int, Int>> {
            val lengths = Array(before.size + 1) { IntArray(after.size + 1) }
            for (i in before.indices.reversed()) {
                for (j in after.indices.reversed()) {
                    lengths[i][j] =
                        if (before[i].key == after[j].key) {
                            lengths[i + 1][j + 1] + 1
                        } else {
                            maxOf(lengths[i + 1][j], lengths[i][j + 1])
                        }
                }
            }
            val common = ArrayList<Pair<Int, Int>>()
            var i = 0
            var j = 0
            while (i < before.size && j < after.size) {
                when {
                    before[i].key == after[j].key -> common += i++ to j++
                    lengths[i + 1][j] >= lengths[i][j + 1] -> i++
                    else -> j++
                }
            }
            return common
        }

        private fun part(
            original: String,
            removed: List<Word>,
            corrected: String,
            added: List<Word>,
        ): ChangedPart {
            val addedRange = added.takeIf { it.isNotEmpty() }?.let { TextRange(it.first().start, it.last().end) }
            return ChangedPart(
                removed =
                    removed
                        .takeIf { it.isNotEmpty() }
                        ?.let {
                            original.substring(
                                it.first().start,
                                it.last().end,
                            )
                        }.orEmpty(),
                added = addedRange?.let { corrected.substring(it.start, it.end) }.orEmpty(),
                removedWords = removed.size,
                addedWords = added.size,
                addedRange = addedRange,
            )
        }
    }
}
