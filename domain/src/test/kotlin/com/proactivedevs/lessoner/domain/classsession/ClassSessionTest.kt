package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class ClassSessionTest {
    private val now = Instant.parse("2026-10-13T10:00:00Z")

    private fun aSession(endedAt: Instant? = null): ClassSession =
        Instancio.create(ClassSession::class.java).copy(startedAt = this.now.minusSeconds(3600), endedAt = endedAt)

    @Test
    fun givenNoActiveSession_whenStart_thenStartsWithoutEndTime() {
        // Given
        val ownerId = Instancio.create(OwnerId::class.java)
        val title = ClassSessionTitle.of("Clase con Sarah")

        // When
        val session = ClassSession.start(ownerId, title, null, this.now, active = null)

        // Then
        assertThat(session.ownerId).isEqualTo(ownerId)
        assertThat(session.title).isEqualTo(title)
        assertThat(session.note).isNull()
        assertThat(session.startedAt).isEqualTo(this.now)
        assertThat(session.endedAt).isNull()
        assertThat(session.isActive).isTrue()
    }

    @Test
    fun givenActiveSession_whenStart_thenFailsWithItsData() {
        // Given
        val active = aSession().copy(title = ClassSessionTitle.of("Clase con Sarah"), note = null)

        // When / Then
        assertThatThrownBy {
            ClassSession.start(active.ownerId, null, null, this.now, active)
        }.isInstanceOfSatisfying(FunctionalException::class.java) {
            assertThat(it.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE.code)
            assertThat(it.status).isEqualTo(409)
            assertThat(it.details).containsEntry(
                "activeSession",
                mapOf(
                    "id" to active.id.value,
                    "title" to "Clase con Sarah",
                    "note" to null,
                    "startedAt" to active.startedAt,
                    "endedAt" to null,
                ),
            )
        }
    }

    @Test
    fun givenActiveSession_whenFinish_thenSetsEndTime() {
        // When
        val finished = aSession().finish(this.now)

        // Then
        assertThat(finished.endedAt).isEqualTo(this.now)
        assertThat(finished.isActive).isFalse()
    }

    @Test
    fun givenFinishedSession_whenFinish_thenFails() {
        // Given
        val finished = aSession(endedAt = this.now)

        // When / Then
        assertThatThrownBy { finished.finish(this.now.plusSeconds(1)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_FINISHED.code)
                assertThat(it.status).isEqualTo(409)
            }
        assertThat(finished.endedAt).isEqualTo(this.now)
    }

    @Test
    fun givenActiveSession_whenDurationMinutes_thenIsNull() {
        assertThat(aSession().durationMinutes()).isNull()
    }

    @Test
    fun givenWholeMinutes_whenDurationMinutes_thenCountsThem() {
        val session =
            aSession(endedAt = Instant.parse("2026-10-13T19:05:00Z"))
                .copy(startedAt = Instant.parse("2026-10-13T18:00:00Z"))

        assertThat(session.durationMinutes()).isEqualTo(65)
    }

    @Test
    fun givenSeconds_whenDurationMinutes_thenCountsClockMinutes() {
        val session =
            aSession(endedAt = Instant.parse("2026-10-13T19:05:10Z"))
                .copy(startedAt = Instant.parse("2026-10-13T18:00:40Z"))

        assertThat(session.durationMinutes()).isEqualTo(65)
    }

    @Test
    fun givenSameMinute_whenDurationMinutes_thenIsZero() {
        val session =
            aSession(endedAt = Instant.parse("2026-10-13T18:00:59Z"))
                .copy(startedAt = Instant.parse("2026-10-13T18:00:01Z"))

        assertThat(session.durationMinutes()).isZero()
    }

    @Test
    fun givenSession_whenDescribe_thenReplacesTitleAndNoteKeepingTimes() {
        // Given
        val session = aSession(endedAt = this.now)

        // When
        val described = session.describe(null, ClassSessionNote.of("Unit 4"))

        // Then
        assertThat(described.title).isNull()
        assertThat(described.note).isEqualTo(ClassSessionNote.of("Unit 4"))
        assertThat(described.startedAt).isEqualTo(session.startedAt)
        assertThat(described.endedAt).isEqualTo(session.endedAt)
    }

    @Test
    fun givenSessionStartedAtTheEndOfOctober_whenStartMonth_thenDependsOnTheZone() {
        // Given
        val session = aSession().copy(startedAt = Instant.parse("2026-10-31T23:30:00Z"))

        // When / Then
        assertThat(session.startMonth(ZoneId.of("Europe/Madrid"))).isEqualTo(YearMonth.of(2026, 11))
        assertThat(session.startMonth(ZoneId.of("UTC"))).isEqualTo(YearMonth.of(2026, 10))
    }
}
