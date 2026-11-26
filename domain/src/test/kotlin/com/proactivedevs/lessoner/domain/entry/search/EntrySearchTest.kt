package com.proactivedevs.lessoner.domain.entry.search

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource

class EntrySearchTest {
    @ParameterizedTest
    @MethodSource("cases")
    fun givenCase_whenRangesIn_thenMatchesAsExpected(case: EntrySearchCase) {
        assertThat(EntrySearch.of(case.query).rangesIn(case.text).isNotEmpty()).isEqualTo(case.matches)
    }

    @Test
    fun givenExactMatchInAnotherCase_whenRangesIn_thenReturnsItsRange() {
        val ranges = EntrySearch.of("EXPECTED").rangesIn("It is expected that the guys will come.")

        assertThat(ranges).containsExactly(TextRange(6, 14))
    }

    @Test
    fun givenSeveralExactMatches_whenRangesIn_thenReturnsEachOneWithoutOverlapping() {
        val ranges = EntrySearch.of("aa").rangesIn("aaa baa")

        assertThat(ranges).containsExactly(TextRange(0, 2), TextRange(5, 7))
    }

    @Test
    fun givenTypo_whenRangesIn_thenReturnsTheWholeWordInEveryField() {
        val search = EntrySearch.of("expectd")
        val explanation = "sujeto + «be expected to»"
        val start = explanation.indexOf("expected")

        assertThat(search.rangesIn("The guys are expected to come.")).containsExactly(TextRange(13, 21))
        assertThat(search.rangesIn(explanation)).containsExactly(TextRange(start, start + "expected".length))
    }

    @Test
    fun givenSeveralWords_whenRangesIn_thenReturnsEveryWordThatFits() {
        val ranges = EntrySearch.of("expectd to come").rangesIn("The guys are expected to come.")

        assertThat(ranges).containsExactly(TextRange(13, 21), TextRange(22, 24), TextRange(25, 29))
    }

    @Test
    fun givenAccentInTheText_whenRangesIn_thenCoversTheOriginalCharacters() {
        val text = "Suena más natural"

        assertThat(EntrySearch.of("mas").rangesIn(text)).containsExactly(TextRange(6, 9))
        assertThat(text.substring(6, 9)).isEqualTo("más")
    }

    @Test
    fun givenSharpS_whenRangesIn_thenMapsBackToTheOriginalText() {
        assertThat(EntrySearch.of("strasse").rangesIn("Straße und")).containsExactly(TextRange(0, 6))
        assertThat(EntrySearch.of("ss").rangesIn("Una ß")).containsExactly(TextRange(4, 5))
    }

    @Test
    fun givenPrefixOfATag_whenRangesIn_thenReturnsThePrefix() {
        assertThat(EntrySearch.of("prepo").rangesIn("Preposiciones")).containsExactly(TextRange(0, 5))
    }

    @Test
    fun givenWordsInDifferentTexts_whenRangesIn_thenReturnsNothingForEach() {
        val search = EntrySearch.of("phrasal verb")

        assertThat(search.rangesIn("Use the phrasal form here.")).isEmpty()
        assertThat(search.rangesIn("The verb is wrong.")).isEmpty()
    }

    @Test
    fun givenNoText_whenRangesIn_thenReturnsNothing() {
        assertThat(EntrySearch.of("expected").rangesIn(null)).isEmpty()
        assertThat(EntrySearch.of("expected").rangesIn("")).isEmpty()
    }

    @Test
    fun givenOnlyMarks_whenRangesIn_thenReturnsNothing() {
        assertThat(EntrySearch.of("́́").rangesIn("café")).isEmpty()
    }

    @Test
    fun givenSpaces_whenOf_thenTrimsAndCollapsesThem() {
        assertThat(EntrySearch.of("  expected   to  ").value).isEqualTo("expected to")
    }

    @ParameterizedTest
    @ValueSource(strings = ["a", "  a  ", "   "])
    fun givenTooShort_whenOf_thenFails(raw: String) {
        assertThat(EntrySearch.ofOrNull(raw)).isNull()
        assertThatThrownBy { EntrySearch.of(raw) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenLimits_whenOf_thenAcceptsThemAndRejectsLonger() {
        assertThat(EntrySearch.of("ab").value).isEqualTo("ab")
        assertThat(EntrySearch.of("a".repeat(EntrySearch.MAX_LENGTH)).value).hasSize(EntrySearch.MAX_LENGTH)
        assertThat(EntrySearch.ofOrNull("a".repeat(EntrySearch.MAX_LENGTH + 1))).isNull()
    }

    companion object {
        @JvmStatic
        fun cases() = EntrySearchCases.ALL
    }
}
