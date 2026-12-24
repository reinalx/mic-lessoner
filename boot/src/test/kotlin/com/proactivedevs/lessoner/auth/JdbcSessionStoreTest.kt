package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

class JdbcSessionStoreTest {
    private val jdbcTemplate = mockk<JdbcTemplate>()
    private val store = JdbcSessionStore(this.jdbcTemplate, "lessoner.spring_session")

    @Test
    fun givenOpenSessions_whenCloseAllOf_thenDeletesOnlyThoseOfThatOwner() {
        val ownerId = OwnerId(UUID.randomUUID())
        every {
            jdbcTemplate.update(
                "DELETE FROM lessoner.spring_session WHERE principal_name = ?",
                ownerId.value.toString(),
            )
        } returns 3

        assertThat(this.store.closeAllOf(ownerId)).isEqualTo(3)
    }
}
