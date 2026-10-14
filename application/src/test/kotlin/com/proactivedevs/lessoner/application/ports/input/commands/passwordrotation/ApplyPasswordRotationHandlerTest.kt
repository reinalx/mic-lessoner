package com.proactivedevs.lessoner.application.ports.input.commands.passwordrotation

import com.proactivedevs.lessoner.application.ports.output.auth.PasswordFingerprintRepository
import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import org.instancio.Instancio
import org.junit.jupiter.api.Test

class ApplyPasswordRotationHandlerTest {
    private val passwordFingerprintRepository = mockk<PasswordFingerprintRepository>()
    private val sessionStore = mockk<SessionStore>()
    private val handler = ApplyPasswordRotationHandler(this.passwordFingerprintRepository, this.sessionStore)
    private val ownerId = Instancio.create(OwnerId::class.java)
    private val fingerprint = Instancio.create(PasswordFingerprint::class.java)
    private val command = ApplyPasswordRotationCommand(this.ownerId, this.fingerprint)

    @Test
    fun givenNoStoredFingerprint_whenExecute_thenClosesAllSessionsAndStoresTheFingerprint() {
        // Given
        every {
            passwordFingerprintRepository.find(
                ownerId,
            )
        } returns null
        every { sessionStore.closeAll() } returns 0
        every { passwordFingerprintRepository.save(any(), any()) } just Runs

        // When
        this.handler.execute(this.command)

        // Then
        verify { sessionStore.closeAll() }
        verify { passwordFingerprintRepository.save(ownerId, fingerprint) }
    }

    @Test
    fun givenAnotherStoredFingerprint_whenExecute_thenClosesAllSessionsAndReplacesTheFingerprint() {
        // Given
        val previous = PasswordFingerprint.of("previous hash")
        every {
            passwordFingerprintRepository.find(
                ownerId,
            )
        } returns previous
        every { sessionStore.closeAll() } returns 2
        every { passwordFingerprintRepository.save(any(), any()) } just Runs

        // When
        this.handler.execute(this.command)

        // Then
        verify { sessionStore.closeAll() }
        verify { passwordFingerprintRepository.save(ownerId, fingerprint) }
    }

    @Test
    fun givenSameStoredFingerprint_whenExecute_thenKeepsTheSessions() {
        // Given
        every {
            passwordFingerprintRepository.find(
                ownerId,
            )
        } returns this.fingerprint

        // When
        this.handler.execute(this.command)

        // Then
        verify(exactly = 0) { sessionStore.closeAll() }
        verify(exactly = 0) { passwordFingerprintRepository.save(any(), any()) }
    }
}
