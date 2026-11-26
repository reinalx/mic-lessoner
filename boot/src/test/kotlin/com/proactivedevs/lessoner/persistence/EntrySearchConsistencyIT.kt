package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.entry.search.EntrySearchCase
import com.proactivedevs.lessoner.domain.entry.search.EntrySearchCases
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

@IntegrationTest
class EntrySearchConsistencyIT {
    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @ParameterizedTest
    @MethodSource("cases")
    fun givenCase_whenMatchedInPostgresqlAndInTheDomain_thenBothAgree(case: EntrySearchCase) {
        val search = EntrySearch.of(case.query)
        val inPostgresql =
            this.jdbcTemplate.queryForObject(
                "select lessoner_text_matches(?, ?)",
                Boolean::class.java,
                case.text,
                search.value,
            )

        assertThat(search.rangesIn(case.text).isNotEmpty()).isEqualTo(inPostgresql)
    }

    companion object {
        private val EXTRA_CASES =
            listOf(
                "Con «be expected to»",
                "It’s a don’t",
                "Øresund – Łódź – Æsop … ¿qué?",
                "Straße, ÑANDÚ, Über",
                "x2 and 2x",
            ).flatMap { text ->
                listOf(
                    "be expected",
                    "it's",
                    "don't",
                    "oresund",
                    "lodz",
                    "aesop",
                    "que",
                    "strasse",
                    "nandu",
                    "uber",
                    "x2",
                ).map { EntrySearchCase(text, it, false) }
            }

        @JvmStatic
        fun cases() = EntrySearchCases.ALL + EXTRA_CASES
    }
}
