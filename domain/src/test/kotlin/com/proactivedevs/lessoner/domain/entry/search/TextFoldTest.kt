package com.proactivedevs.lessoner.domain.entry.search

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class TextFoldTest {
    @Test
    fun givenAccentsAndCapitals_whenOf_thenFoldsThem() {
        assertThat(TextFold.of("Gramática").folded).isEqualTo("gramatica")
        assertThat(TextFold.of("ÑANDÚ Über").folded).isEqualTo("nandu uber")
    }

    @Test
    fun givenSharpS_whenOf_thenExpandsItAndKeepsTheOriginalIndices() {
        val fold = TextFold.of("aßb")

        assertThat(fold.folded).isEqualTo("assb")
        assertThat(fold.originalRange(1, 3)).isEqualTo(TextRange(1, 2))
        assertThat(fold.originalRange(3, 4)).isEqualTo(TextRange(2, 3))
    }

    @Test
    fun givenLettersAndPunctuationThatUnaccentRewrites_whenOf_thenRewritesThem() {
        assertThat(TextFold.of("Æsop Œuvre Øre Łódź Đak").folded).isEqualTo("aesop oeuvre ore lodz dak")
        assertThat(TextFold.of("don’t «be» – ¿sí?…").folded).isEqualTo("don't <<be>> - ?si?...")
    }

    @Test
    fun givenDecomposedAccent_whenOf_thenMapsToTheWholeOriginalCharacter() {
        val fold = TextFold.of("café x")

        assertThat(fold.folded).isEqualTo("cafe x")
        assertThat(fold.originalRange(0, 4)).isEqualTo(TextRange(0, 4))
    }

    @Test
    fun givenSurrogatePair_whenOf_thenKeepsUtf16Offsets() {
        val fold = TextFold.of("😀 hi")

        assertThat(fold.originalRange(3, 5)).isEqualTo(TextRange(3, 5))
    }
}
