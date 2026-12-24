package com.proactivedevs.lessoner.application.ports.input.queries.listusers

import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.application.readmodels.user.UserSummary
import com.proactivedevs.lessoner.domain.auth.Username
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Instant

class ListUsersHandlerTest {
    private val userRepository = mockk<UserRepository>()
    private val handler = ListUsersHandler(this.userRepository)

    @Test
    fun givenUsers_whenExecute_thenReturnsTheirSummariesWithoutHashes() {
        val summary = UserSummary(Instancio.create(Username::class.java), false, Instant.EPOCH)
        every { userRepository.findAll() } returns listOf(summary)

        assertThat(this.handler.execute(ListUsersQuery)).containsExactly(summary)
        assertThat(UserSummary::class.java.declaredFields.map { it.name }).doesNotContain("passwordHash")
    }
}
