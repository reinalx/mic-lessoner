package com.proactivedevs.lessoner.application.ports.input.commands.logout

import com.proactivedevs.lessoner.application.ports.output.auth.AuthSession
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

class LogOutHandlerTest {
    private val authSession = mockk<AuthSession>()
    private val handler = LogOutHandler(this.authSession)

    @Test
    fun givenCommand_whenExecute_thenEndsTheSession() {
        // Given
        every { authSession.end() } just Runs

        // When
        this.handler.execute(LogOutCommand)

        // Then
        verify(exactly = 1) { authSession.end() }
    }
}
