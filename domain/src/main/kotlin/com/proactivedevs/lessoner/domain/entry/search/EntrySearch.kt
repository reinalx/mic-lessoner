package com.proactivedevs.lessoner.domain.entry.search

data class EntrySearch private constructor(
    val value: String,
) {
    private val foldedQuery = TextFold.of(this.value).folded
    private val tokens = words(this.foldedQuery).map { it.value }

    fun rangesIn(text: String?): List<TextRange> {
        if (text.isNullOrEmpty() || this.foldedQuery.isEmpty()) return emptyList()
        val fold = TextFold.of(text)
        return exactRanges(fold).ifEmpty { wordRanges(fold) }
    }

    private fun exactRanges(fold: TextFold): List<TextRange> =
        generateSequence(fold.folded.indexOf(this.foldedQuery).takeIf { it >= 0 }) { previous ->
            fold.folded.indexOf(this.foldedQuery, previous + this.foldedQuery.length).takeIf { it >= 0 }
        }.map { fold.originalRange(it, it + this.foldedQuery.length) }
            .toList()

    private fun wordRanges(fold: TextFold): List<TextRange> {
        val words = words(fold.folded)
        val everyTokenFits =
            this.tokens.isNotEmpty() && this.tokens.all { token -> words.any { fits(token, it.value) } }
        if (!everyTokenFits) return emptyList()
        return words
            .filter { word -> this.tokens.any { fits(it, word.value) } }
            .map { fold.originalRange(it.range.first, it.range.last + 1) }
    }

    private fun fits(
        token: String,
        word: String,
    ): Boolean {
        if (word.startsWith(token)) return true
        val maxErrors = TypoTolerance.maxErrors(token)
        return maxErrors > 0 &&
            (
                TypoTolerance.osaWithin(token, word, maxErrors) ||
                    TypoTolerance.osaWithin(token, word.take(token.length), maxErrors)
            )
    }

    companion object {
        const val MIN_LENGTH = 2
        const val MAX_LENGTH = 100
        private val SPACES = Regex("\\s+")
        private val WORD = Regex("[\\p{L}\\p{N}']+")

        fun of(raw: String): EntrySearch =
            requireNotNull(ofOrNull(raw)) { "A search must have between $MIN_LENGTH and $MAX_LENGTH characters" }

        fun ofOrNull(raw: String): EntrySearch? =
            raw
                .replace(SPACES, " ")
                .trim()
                .takeIf { it.length in MIN_LENGTH..MAX_LENGTH }
                ?.let(::EntrySearch)

        private fun words(folded: String): List<MatchResult> = WORD.findAll(folded).toList()
    }
}
