package com.proactivedevs.lessoner.domain.entry.search

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TypoToleranceTest {
    @ParameterizedTest
    @CsvSource("abcd,0", "abcde,1", "abcdefg,1", "abcdefgh,2", "abcdefghijk,2")
    fun givenTokenLength_whenMaxErrors_thenReturnsItsTolerance(
        token: String,
        expected: Int,
    ) {
        assertThat(TypoTolerance.maxErrors(token)).isEqualTo(expected)
    }

    @ParameterizedTest
    @CsvSource(
        "recieve,receive,1,true",
        "freind,friend,1,true",
        "expectd,expected,1,true",
        "receive,receive,0,true",
        "reseeve,receive,1,false",
        "should,could,1,false",
        "purple,people,1,false",
        "exsplaind,explained,2,true",
        "abc,abcdef,2,false",
    )
    fun givenWords_whenOsaWithin_thenComparesTheirDistance(
        a: String,
        b: String,
        maxErrors: Int,
        expected: Boolean,
    ) {
        assertThat(TypoTolerance.osaWithin(a, b, maxErrors)).isEqualTo(expected)
    }
}
