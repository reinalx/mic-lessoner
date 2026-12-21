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
import java.time.temporal.ChronoUnit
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
        startedAt: Instant = this.startedAt,
        id: ClassSessionId = ClassSessionId.new(),
    ) = ClassSession(
        id = id,
        ownerId = ownerId,
        title = ClassSessionTitle.of("Clase con Sarah"),
        note = ClassSessionNote.of("Passive voice"),
        startedAt = startedAt,
        endedAt = endedAt,
    )

    private fun finished(
        daysAgo: Long,
        ownerId: OwnerId = this.owner,
        id: ClassSessionId = ClassSessionId.new(),
    ): ClassSession {
        val start = this.startedAt.minus(daysAgo, ChronoUnit.DAYS)
        return session(ownerId = ownerId, startedAt = start, endedAt = start.plusSeconds(3600), id = id)
            .also(this.repository::save)
    }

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

    @Test
    fun givenFinishedActiveAndForeignSessions_whenFindFinished_thenOnlyTheFinishedOnesOfTheOwnerMostRecentFirst() {
        // Given
        val oldest = finished(daysAgo = 9)
        val newest = finished(daysAgo = 1)
        val middle = finished(daysAgo = 5)
        finished(daysAgo = 2, ownerId = this.otherOwner)
        this.repository.save(session())

        // When
        val result = this.repository.findFinished(this.owner, 0, 20)

        // Then
        assertThat(result.items).containsExactly(newest, middle, oldest)
        assertThat(result.totalElements).isEqualTo(3)
        assertThat(result.totalPages).isEqualTo(1)
        assertThat(result.page).isZero()
        assertThat(result.size).isEqualTo(20)
    }

    @Test
    fun givenSessionsStartedAtTheSameTime_whenFindFinished_thenTheIdBreaksTheTie() {
        // Given
        val low = finished(daysAgo = 3, id = ClassSessionId(UUID.fromString("00000000-0000-0000-0000-000000000001")))
        val high = finished(daysAgo = 3, id = ClassSessionId(UUID.fromString("00000000-0000-0000-0000-000000000002")))

        // When / Then
        assertThat(this.repository.findFinished(this.owner, 0, 20).items).containsExactly(high, low)
    }

    @Test
    fun givenFiveFinishedSessions_whenFindFinishedByPage_thenSplitsThemWithoutRepeating() {
        // Given
        val sessions = (1L..5L).map { finished(daysAgo = it) }

        // When
        val first = this.repository.findFinished(this.owner, 0, 2)
        val second = this.repository.findFinished(this.owner, 1, 2)
        val last = this.repository.findFinished(this.owner, 2, 2)
        val beyond = this.repository.findFinished(this.owner, 3, 2)

        // Then
        assertThat(first.items).containsExactlyElementsOf(sessions.subList(0, 2))
        assertThat(second.items).containsExactlyElementsOf(sessions.subList(2, 4))
        assertThat(last.items).containsExactly(sessions[4])
        assertThat(listOf(first, second, last).map { it.totalElements to it.totalPages }).containsOnly(5L to 3)
        assertThat(beyond.items).isEmpty()
        assertThat(beyond.totalElements).isEqualTo(5)
    }

    @Test
    fun givenNoFinishedSessions_whenFindFinished_thenEmptyWithZeroPages() {
        // When
        val result = this.repository.findFinished(this.owner, 0, 20)

        // Then
        assertThat(result.items).isEmpty()
        assertThat(result.totalElements).isZero()
        assertThat(result.totalPages).isZero()
    }

    @Test
    fun givenSessionsAroundTheRange_whenCountFinishedStartedBetween_thenCountsOnlyTheFinishedOnesOfTheOwnerInsideIt() {
        // Given
        val from = this.startedAt.minus(5, ChronoUnit.DAYS)
        val to = this.startedAt
        finished(daysAgo = 5)
        finished(daysAgo = 3)
        finished(daysAgo = 1)
        finished(daysAgo = 0)
        finished(daysAgo = 6)
        finished(daysAgo = 2, ownerId = this.otherOwner)
        this.repository.save(session(startedAt = this.startedAt.minus(4, ChronoUnit.DAYS)))

        // When
        val count = this.repository.countFinishedStartedBetween(this.owner, from, to)

        // Then
        assertThat(count).isEqualTo(3)
    }

    @Test
    fun givenFinishedAndActiveSessions_whenCountFinishedEndedAfter_thenCountsOnlyTheOwnersEndedAfterTheInstant() {
        // Given
        val since = this.startedAt.plusSeconds(3600)
        this.repository.save(session(endedAt = since))
        this.repository.save(session(endedAt = since.plusSeconds(1)))
        this.repository.save(session(startedAt = since, endedAt = since.plusSeconds(7200)))
        this.repository.save(session(startedAt = since))
        this.repository.save(session(ownerId = this.otherOwner, endedAt = since.plusSeconds(60)))

        // When
        val count = this.repository.countFinishedEndedAfter(this.owner, since)

        // Then
        assertThat(count).isEqualTo(2)
    }

    companion object {
        private const val LOCK_WAIT_MILLIS = 300L
    }
}
