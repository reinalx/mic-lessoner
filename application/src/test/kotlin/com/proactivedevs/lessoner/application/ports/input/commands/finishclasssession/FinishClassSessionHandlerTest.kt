package com.proactivedevs.lessoner.application.ports.input.commands.finishclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class FinishClassSessionHandlerTest {
    private val now = Instant.parse("2026-10-13T10:00:00Z")
    private val ownerId = Instancio.create(OwnerId::class.java)
    private val repository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler =
        FinishClassSessionHandler(this.repository, this.currentOwner, Clock.fixed(this.now, ZoneOffset.UTC))

    private fun session(endedAt: Instant? = null): ClassSession =
        Instancio
            .create(ClassSession::class.java)
            .copy(ownerId = this.ownerId, startedAt = this.now.minusSeconds(3600), endedAt = endedAt)

    private fun givenOwnerWith(session: ClassSession?) {
        every { currentOwner.get() } returns ownerId
        every { repository.lockOwner(ownerId) } just Runs
        every { repository.findById(ownerId, any()) } returns session
        every { repository.save(any()) } just Runs
    }

    @Test
    fun givenActiveSession_whenExecute_thenSavesItFinishedWithTheClockTime() {
        // Given
        val session = session()
        givenOwnerWith(session)

        // When
        val finished = this.handler.execute(FinishClassSessionCommand(session.id.value))

        // Then
        assertThat(finished).isEqualTo(session.copy(endedAt = this.now))
        verifyOrder {
            repository.lockOwner(ownerId)
            repository.findById(ownerId, session.id)
            repository.save(finished)
        }
    }

    @Test
    fun givenClock_whenExecute_thenReadsItAfterLockingTheOwner() {
        // Given
        val session = session()
        givenOwnerWith(session)
        val clock = mockk<Clock>()
        every { clock.instant() } returns this.now

        // When
        FinishClassSessionHandler(this.repository, this.currentOwner, clock)
            .execute(FinishClassSessionCommand(session.id.value))

        // Then
        verifyOrder {
            repository.lockOwner(ownerId)
            clock.instant()
        }
    }

    @Test
    fun givenUnknownSession_whenExecute_thenFailsWithNotFoundWithoutSaving() {
        // Given
        givenOwnerWith(null)

        // When / Then
        assertThatThrownBy { this.handler.execute(FinishClassSessionCommand(session().id.value)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
            }
        verify(exactly = 0) { repository.save(any()) }
    }

    @Test
    fun givenFinishedSession_whenExecute_thenFailsWithAlreadyFinishedWithoutSaving() {
        // Given
        val session = session(endedAt = this.now.minusSeconds(60))
        givenOwnerWith(session)

        // When / Then
        assertThatThrownBy { this.handler.execute(FinishClassSessionCommand(session.id.value)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_FINISHED.code)
            }
        verify(exactly = 0) { repository.save(any()) }
    }
}
