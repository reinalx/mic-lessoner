package com.proactivedevs.lessoner.auth

import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate

class JdbcSessionStoreTest {
    private val jdbcTemplate = mockk<JdbcTemplate>()
    private val store = JdbcSessionStore(this.jdbcTemplate, "lessoner.spring_session")

    @Test
    fun givenOpenSessions_whenCloseAll_thenDeletesThemAndReturnsHowManyWereClosed() {
        // Given
        every { jdbcTemplate.update("DELETE FROM lessoner.spring_session") } returns 3

        // When / Then
        assertThat(this.store.closeAll()).isEqualTo(3)
    }
}
