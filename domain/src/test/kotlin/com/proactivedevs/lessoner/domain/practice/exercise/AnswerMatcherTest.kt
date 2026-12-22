package com.proactivedevs.lessoner.domain.practice.exercise

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class AnswerMatcherTest {
    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        quoteCharacter = '"',
        value = [
            "Went.|went",
            "  have   been !  |have been",
            "I’m|I am",
            "I am|I'm",
            "don’t|do not",
            "do not|don‘t",
            "can't|cannot",
            "cannot|can not",
            "can not|can't",
            "won´t|will not",
            "shan`t|shall not",
            "they're|they are",
            "we've|we have",
            "she'll|she will",
            "he's|he is",
            "he's|he has",
            "he has|he's",
            "I'd|I would",
            "I had|I'd",
            "the teacher's|the teacher's",
        ],
    )
    fun givenAToleratedDifference_whenMatches_thenItIsRight(
        written: String,
        expected: String,
    ) {
        assertThat(AnswerMatcher.matches(written, expected)).isTrue()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        quoteCharacter = '"',
        value = [
            "gone|went",
            "he was|he's",
            "I|I am",
            "parents|parents'",
            "teachers|teacher's",
        ],
    )
    fun givenOtherWords_whenMatches_thenItIsWrong(
        written: String,
        expected: String,
    ) {
        assertThat(AnswerMatcher.matches(written, expected)).isFalse()
    }

    @Test
    fun givenNothingWritten_whenMatches_thenItIsWrong() {
        assertThat(AnswerMatcher.matches("  ", "went")).isFalse()
    }
}
