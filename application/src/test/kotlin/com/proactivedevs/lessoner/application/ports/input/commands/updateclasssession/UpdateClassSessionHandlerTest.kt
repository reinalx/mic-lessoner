package com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant

class UpdateClassSessionHandlerTest {
    private val ownerId = Instancio.create(OwnerId::class.java)
    private val repository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = UpdateClassSessionHandler(this.repository, this.currentOwner)

    private fun session(endedAt: Instant?): ClassSession =
        Instancio
            .create(ClassSession::class.java)
            .copy(ownerId = this.ownerId, startedAt = Instant.parse("2026-10-13T09:00:00Z"), endedAt = endedAt)

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun givenOwnedSession_whenExecute_thenReplacesTitleAndNote(finished: Boolean) {
        // Given
        val session = session(endedAt = if (finished) Instant.parse("2026-10-13T10:00:00Z") else null)
        every { currentOwner.get() } returns ownerId
        every { repository.findById(ownerId, session.id) } returns session
        every { repository.save(any()) } just Runs

        // When
        val updated = this.handler.execute(UpdateClassSessionCommand(session.id.value, " Clase con Sarah ", "Unit 4"))

        // Then
        assertThat(updated)
            .isEqualTo(
                session.copy(title = ClassSessionTitle.of("Clase con Sarah"), note = ClassSessionNote.of("Unit 4")),
            )
        verify(exactly = 1) { repository.save(updated) }
    }

    @Test
    fun givenBlankTitle_whenExecute_thenRemovesTitle() {
        // Given
        val session = session(endedAt = null)
        every { currentOwner.get() } returns ownerId
        every { repository.findById(ownerId, session.id) } returns session
        every { repository.save(any()) } just Runs

        // When
        val updated = this.handler.execute(UpdateClassSessionCommand(session.id.value, "   ", null))

        // Then
        assertThat(updated.title).isNull()
        assertThat(updated.note).isNull()
    }

    @Test
    fun givenSessionNotFoundForOwner_whenExecute_thenFailsWithNotFound() {
        // Given
        val session = session(endedAt = null)
        every { currentOwner.get() } returns ownerId
        every { repository.findById(ownerId, session.id) } returns null

        // When / Then
        assertThatThrownBy { this.handler.execute(UpdateClassSessionCommand(session.id.value, null, null)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
            }
        verify(exactly = 0) { repository.save(any()) }
    }
}
