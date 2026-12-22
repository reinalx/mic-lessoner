package com.proactivedevs.lessoner.application.ports.input.commands.deleteentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.practice.PracticeInvalidation
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class DeleteEntryHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val classSessionRepository = mockk<ClassSessionRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val practiceInvalidation = mockk<PracticeInvalidation>(relaxed = true)
    private val now = Instant.parse("2026-11-21T10:00:00Z")
    private val handler =
        DeleteEntryHandler(
            this.entryRepository,
            this.classSessionRepository,
            this.currentOwner,
            this.practiceInvalidation,
            Clock.fixed(this.now, ZoneOffset.UTC),
        )
    private val owner = Instancio.create(OwnerId::class.java)
    private val entryId = UUID.randomUUID()
    private val id = EntryId(this.entryId)

    @BeforeEach
    fun setUp() {
        every { currentOwner.get() } returns owner
        every { classSessionRepository.lockOwner(owner) } just runs
        every { entryRepository.purgeDeletedExcept(owner, id) } just runs
    }

    @Test
    fun givenOwnEntry_whenExecute_thenLocksOwnerMarksItWithClockDateAndPurgesTheOthers() {
        // Given
        every { entryRepository.markDeleted(owner, id, now) } returns true

        // When
        this.handler.execute(DeleteEntryCommand(this.entryId))

        // Then
        verifyOrder {
            classSessionRepository.lockOwner(owner)
            practiceInvalidation.lock(owner)
            entryRepository.markDeleted(owner, id, now)
            entryRepository.purgeDeletedExcept(owner, id)
            practiceInvalidation.skip(owner, id)
        }
    }

    @Test
    fun givenEntryNotMarked_whenExecute_thenFailsWithEntryNotFoundWithoutPurging() {
        // Given
        every { entryRepository.markDeleted(owner, id, now) } returns false

        // When / Then
        assertThatThrownBy { this.handler.execute(DeleteEntryCommand(this.entryId)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.ENTRY_NOT_FOUND.code)
            }
        verify(exactly = 0) { entryRepository.purgeDeletedExcept(any(), any()) }
        verify(exactly = 0) { practiceInvalidation.skip(any(), any()) }
        verify(exactly = 0) { practiceInvalidation.forget(any(), any()) }
    }
}
