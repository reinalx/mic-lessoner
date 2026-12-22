package com.proactivedevs.lessoner.domain.practice.exercise

object AnswerMatcher {
    private val SPACES = Regex("\\s+")
    private val NEGATION = Regex("(.+)n't")
    private val SUFFIX = Regex("(.*)'(s|d|m|re|ve|ll)")
    private val NEGATED_STEMS = mapOf("ca" to "can", "wo" to "will", "sha" to "shall")
    private val EXPANSIONS =
        mapOf(
            "s" to setOf("is", "has"),
            "d" to setOf("would", "had"),
            "m" to setOf("am"),
            "re" to setOf("are"),
            "ve" to setOf("have"),
            "ll" to setOf("will"),
        )

    fun matches(
        written: String,
        expected: String,
    ): Boolean {
        val given = wordsOf(written)
        val wanted = wordsOf(expected)
        return given.size == wanted.size && given.zip(wanted).all { (one, other) -> one.any(other::contains) }
    }

    /** Each word with the ways it can be read, so ambiguous contractions do not multiply the sentences. */
    private fun wordsOf(sentence: String): List<Set<String>> =
        normalizedWord(sentence)
            .trimEnd { it.isWhitespace() || (it != '\'' && it.isPunctuation()) }
            .split(SPACES)
            .filter { it.isNotEmpty() }
            .flatMap(::expanded)

    private fun expanded(word: String): List<Set<String>> {
        if (word == "cannot") return listOf(setOf("can"), setOf("not"))
        NEGATION.matchEntire(word)?.let {
            val stem = it.groupValues[1]
            return listOf(setOf(NEGATED_STEMS[stem] ?: stem), setOf("not"))
        }
        val suffixed = SUFFIX.matchEntire(word) ?: return listOf(setOf(word))
        val (stem, suffix) = suffixed.destructured
        return listOfNotNull(stem.takeIf { it.isNotEmpty() }?.let(::setOf), EXPANSIONS.getValue(suffix))
    }
}
