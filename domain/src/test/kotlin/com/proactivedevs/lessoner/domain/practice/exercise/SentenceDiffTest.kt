package com.proactivedevs.lessoner.domain.practice.exercise

import com.proactivedevs.lessoner.domain.entry.search.TextRange
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SentenceDiffTest {
    @Test
    fun givenOneChangedPart_whenOf_thenReturnsWhatWasSaidAndItsRange() {
        val diff =
            SentenceDiff.of("Yesterday I have gone to the supermarket.", "Yesterday I went to the supermarket.")

        assertThat(diff.parts).containsExactly(ChangedPart("have gone", "went", 2, 1, TextRange(12, 16)))
        assertThat(diff.originalWords).isEqualTo(7)
        assertThat(diff.correctedWords).isEqualTo(6)
    }

    @Test
    fun givenTwoChangedParts_whenOf_thenReturnsBoth() {
        val diff = SentenceDiff.of("I am living here from 2019.", "I have been living here since 2019.")

        assertThat(diff.parts.map { it.removed to it.added })
            .containsExactly("am" to "have been", "from" to "since")
    }

    @Test
    fun givenAMissingWord_whenOf_thenNothingWasSaidThere() {
        val diff = SentenceDiff.of("I listen music every day.", "I listen to music every day.")

        assertThat(diff.parts).containsExactly(ChangedPart("", "to", 0, 1, TextRange(9, 11)))
    }

    @Test
    fun givenAnExtraWord_whenOf_thenNothingWasAdded() {
        val diff = SentenceDiff.of("I am agree with you.", "I agree with you.")

        assertThat(diff.parts).containsExactly(ChangedPart("am", "", 1, 0, null))
    }

    @Test
    fun givenOnlyCapitalsPunctuationAndApostrophes_whenOf_thenNothingChanged() {
        assertThat(SentenceDiff.of("i think so", "I think so.").parts).isEmpty()
        assertThat(SentenceDiff.of("I don't know - really", "I don’t know, really!").parts).isEmpty()
    }

    @Test
    fun givenAChangeAtTheEnd_whenOf_thenTheRangeLeavesThePunctuationOut() {
        val diff = SentenceDiff.of("It is in the \"table\".", "It is on the \"desk\".")

        assertThat(diff.parts.map { it.added }).containsExactly("on", "desk")
        assertThat(diff.parts.last().addedRange).isEqualTo(TextRange(14, 18))
    }
}
