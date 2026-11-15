package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

@IntegrationTest
class ClassSessionRepositoryIT {
    @Autowired
    private lateinit var repository: ClassSessionRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val owner = OwnerId(UUID.randomUUID())
    private val otherOwner = OwnerId(UUID.randomUUID())
    private val startedAt = Instant.parse("2026-10-13T10:00:00Z")

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.entry where class_session_id is not null")
        this.jdbcTemplate.update("delete from lessoner.class_session")
    }

    private fun session(
        ownerId: OwnerId = this.owner,
        endedAt: Instant? = null,
    ) = ClassSession(
        id = ClassSessionId.new(),
        ownerId = ownerId,
        title = ClassSessionTitle.of("Clase con Sarah"),
        note = ClassSessionNote.of("Passive voice"),
        startedAt = this.startedAt,
        endedAt = endedAt,
    )

    @Test
    fun givenSavedSession_whenFindById_thenReturnsTitleNoteAndTimes() {
        // Given
        val saved = session(endedAt = this.startedAt.plusSeconds(3600))
        this.repository.save(saved)

        // When
        val found = this.repository.findById(this.owner, saved.id)

        // Then
        assertThat(found).isEqualTo(saved)
    }

    @Test
    fun givenSessionWithoutTitleNorNote_whenSaveAndFind_thenKeepsThemNull() {
        // Given
        val saved = session().copy(title = null, note = null)
        this.repository.save(saved)

        // When / Then
        assertThat(this.repository.findActive(this.owner)).isEqualTo(saved)
    }

    @Test
    fun givenSavedSession_whenSaveAgain_thenUpdatesIt() {
        // Given
        val saved = session()
        this.repository.save(saved)

        // When
        this.repository.save(saved.finish(this.startedAt.plusSeconds(60)).describe(null, null))

        // Then
        val found = checkNotNull(this.repository.findById(this.owner, saved.id))
        assertThat(found.endedAt).isEqualTo(this.startedAt.plusSeconds(60))
        assertThat(found.title).isNull()
        assertThat(this.repository.findActive(this.owner)).isNull()
    }

    @Test
    fun givenSessionsOfAnotherOwner_whenFind_thenDoesNotReturnThem() {
        // Given
        val foreign = session(ownerId = this.otherOwner)
        this.repository.save(foreign)

        // When / Then
        assertThat(this.repository.findActive(this.owner)).isNull()
        assertThat(this.repository.findById(this.owner, foreign.id)).isNull()
        assertThat(this.repository.findActive(this.otherOwner)).isEqualTo(foreign)
    }

    @Test
    fun givenActiveSession_whenSavingAnotherActiveOfTheSameOwner_thenIndexRejectsIt() {
        // Given
        this.repository.save(session())

        // When / Then
        assertThatThrownBy { this.repository.save(session()) }.isInstanceOf(DataIntegrityViolationException::class.java)
    }

    @Test
    fun givenActiveSessionOfAnotherOwner_whenSavingActive_thenIsAccepted() {
        // Given
        this.repository.save(session(ownerId = this.otherOwner))

        // When
        this.repository.save(session())

        // Then
        assertThat(this.repository.findActive(this.owner)).isNotNull()
    }

    @Test
    fun givenActiveAndFinishedSessions_whenSavingActive_thenIsAccepted() {
        // Given
        this.repository.save(session(endedAt = this.startedAt.plusSeconds(60)))

        // When
        this.repository.save(session())

        // Then
        assertThat(this.repository.findActive(this.owner)).isNotNull()
    }

    @Test
    fun givenLockedOwner_whenAnotherTransactionLocksTheSameOwner_thenWaitsForTheFirstToEnd() {
        // Given
        val order = java.util.Collections.synchronizedList(mutableListOf<String>())
        val second =
            Thread {
                this.transactionTemplate.executeWithoutResult {
                    this.repository.lockOwner(this.owner)
                    order += "second"
                }
            }

        // When
        this.transactionTemplate.executeWithoutResult {
            this.repository.lockOwner(this.owner)
            second.start()
            Thread.sleep(LOCK_WAIT_MILLIS)
            order += "first"
        }
        second.join()

        // Then
        assertThat(order).containsExactly("first", "second")
    }

    companion object {
        private const val LOCK_WAIT_MILLIS = 300L
    }
}
