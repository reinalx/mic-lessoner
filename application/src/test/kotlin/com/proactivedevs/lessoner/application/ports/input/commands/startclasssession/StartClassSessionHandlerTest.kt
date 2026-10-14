package com.proactivedevs.lessoner.application.ports.input.commands.startclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class StartClassSessionHandlerTest {
    private val now = Instant.parse("2026-10-13T10:00:00Z")
    private val ownerId = Instancio.create(OwnerId::class.java)
    private val repository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler =
        StartClassSessionHandler(this.repository, this.currentOwner, Clock.fixed(this.now, ZoneOffset.UTC))

    private fun active(): ClassSession =
        Instancio
            .create(ClassSession::class.java)
            .copy(ownerId = this.ownerId, startedAt = this.now.minusSeconds(3600), endedAt = null)

    private fun givenOwnerWith(active: ClassSession?) {
        every { currentOwner.get() } returns ownerId
        every { repository.lockOwner(ownerId) } just Runs
        every { repository.findActive(ownerId) } returns active
        every { repository.save(any()) } just Runs
    }

    @Test
    fun givenNoActiveSession_whenExecute_thenLocksOwnerAndSavesNewSession() {
        // Given
        givenOwnerWith(active = null)

        // When
        val started = this.handler.execute(StartClassSessionCommand(" Clase con Sarah ", "  ", false))

        // Then
        assertThat(started.ownerId).isEqualTo(this.ownerId)
        assertThat(started.title).isEqualTo(ClassSessionTitle.of("Clase con Sarah"))
        assertThat(started.note).isNull()
        assertThat(started.startedAt).isEqualTo(this.now)
        assertThat(started.endedAt).isNull()
        verifyOrder {
            repository.lockOwner(ownerId)
            repository.findActive(ownerId)
            repository.save(started)
        }
    }

    @Test
    fun givenActiveSession_whenExecute_thenFailsWithoutSaving() {
        // Given
        givenOwnerWith(active = active())

        // When / Then
        assertThatThrownBy { this.handler.execute(StartClassSessionCommand(null, null, false)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE.code)
            }
        verify(exactly = 0) { repository.save(any()) }
    }

    @Test
    fun givenActiveSessionAndFinishActive_whenExecute_thenFinishesItAtTheStartOfTheNewOne() {
        // Given
        val active = active()
        givenOwnerWith(active)
        val saved = mutableListOf<ClassSession>()
        every { repository.save(capture(saved)) } just Runs

        // When
        val started = this.handler.execute(StartClassSessionCommand("Clase con Tom", null, true))

        // Then
        assertThat(saved).containsExactly(active.copy(endedAt = this.now), started)
        assertThat(started.startedAt).isEqualTo(this.now)
        assertThat(started.title).isEqualTo(ClassSessionTitle.of("Clase con Tom"))
    }

    @Test
    fun givenNoActiveSessionAndFinishActive_whenExecute_thenOnlySavesTheNewSession() {
        // Given
        givenOwnerWith(active = null)
        val saved = slot<ClassSession>()
        every { repository.save(capture(saved)) } just Runs

        // When
        val started = this.handler.execute(StartClassSessionCommand(null, null, true))

        // Then
        assertThat(saved.captured).isEqualTo(started)
        verify(exactly = 1) { repository.save(any()) }
    }

    @Test
    fun givenClock_whenExecute_thenReadsItAfterLockingTheOwner() {
        // Given
        givenOwnerWith(active = null)
        val clock = mockk<Clock>()
        every { clock.instant() } returns this.now

        // When
        StartClassSessionHandler(this.repository, this.currentOwner, clock)
            .execute(StartClassSessionCommand(null, null, false))

        // Then
        verifyOrder {
            repository.lockOwner(ownerId)
            clock.instant()
        }
    }
}
