package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.search.EntrySearchCase
import com.proactivedevs.lessoner.domain.entry.search.EntrySearchCases
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@IntegrationTest
class EntrySearchSqlIT {
    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @ParameterizedTest
    @MethodSource("cases")
    fun givenCase_whenTextMatches_thenMatchesAsExpected(case: EntrySearchCase) {
        assertThat(textMatches(case.text, case.query)).isEqualTo(case.matches)
    }

    @Test
    fun givenNullText_whenTextMatches_thenIsFalse() {
        assertThat(textMatches(null, "expected")).isFalse()
    }

    @ParameterizedTest
    @CsvSource(
        "recieve,receive,1,true",
        "freind,friend,1,true",
        "expectd,expected,1,true",
        "exsplaind,explained,2,true",
        "reseeve,receive,1,false",
        "should,could,1,false",
        "purple,people,1,false",
        "abc,abcdef,2,false",
    )
    fun givenWords_whenTypoWithin_thenComparesTheirDistance(
        a: String,
        b: String,
        maxErrors: Int,
        expected: Boolean,
    ) {
        val within =
            this.jdbcTemplate.queryForObject(
                "select lessoner_typo_within(?, ?, ?)",
                Boolean::class.java,
                a,
                b,
                maxErrors,
            )

        assertThat(within).isEqualTo(expected)
    }

    @Test
    fun givenAccentsAndCapitals_whenFold_thenRemovesThem() {
        val folded =
            this.jdbcTemplate.queryForObject("select lessoner_fold(?)", String::class.java, "Gramática ÑANDÚ Straße")

        assertThat(folded).isEqualTo("gramatica nandu strasse")
    }

    private fun textMatches(
        text: String?,
        query: String,
    ): Boolean? =
        this.jdbcTemplate.queryForObject(
            "select lessoner_text_matches(?, ?)",
            Boolean::class.java,
            text,
            query,
        )

    companion object {
        @JvmStatic
        fun cases() = EntrySearchCases.ALL
    }
}
