package com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test

class GetActiveClassSessionHandlerTest {
    private val ownerId = Instancio.create(OwnerId::class.java)
    private val repository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = GetActiveClassSessionHandler(this.repository, this.currentOwner)

    @Test
    fun givenActiveSession_whenExecute_thenReturnsIt() {
        // Given
        val active = Instancio.create(ClassSession::class.java)
        every { currentOwner.get() } returns ownerId
        every { repository.findActive(ownerId) } returns active

        // When / Then
        assertThat(this.handler.execute(GetActiveClassSessionQuery)).isEqualTo(active)
    }

    @Test
    fun givenNoActiveSession_whenExecute_thenReturnsNull() {
        // Given
        every { currentOwner.get() } returns ownerId
        every { repository.findActive(ownerId) } returns null

        // When / Then
        assertThat(this.handler.execute(GetActiveClassSessionQuery)).isNull()
    }
}
