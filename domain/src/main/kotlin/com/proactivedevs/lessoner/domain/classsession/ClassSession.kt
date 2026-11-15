package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class ClassSession(
    val id: ClassSessionId,
    val ownerId: OwnerId,
    val title: ClassSessionTitle?,
    val note: ClassSessionNote?,
    val startedAt: Instant,
    val endedAt: Instant? = null,
) {
    val isActive: Boolean get() = this.endedAt == null

    fun finish(now: Instant): ClassSession {
        if (!isActive) throw FunctionalException(ErrorCode.CLASS_SESSION_ALREADY_FINISHED)
        return copy(endedAt = now)
    }

    fun durationMinutes(): Int? =
        this.endedAt?.let {
            ChronoUnit.MINUTES
                .between(
                    this.startedAt.truncatedTo(ChronoUnit.MINUTES),
                    it.truncatedTo(ChronoUnit.MINUTES),
                ).toInt()
        }

    fun startMonth(zone: ZoneId): YearMonth = YearMonth.from(this.startedAt.atZone(zone))

    fun describe(
        title: ClassSessionTitle?,
        note: ClassSessionNote?,
    ): ClassSession = copy(title = title, note = note)

    private fun toDetails(): Map<String, Any?> =
        mapOf(
            "id" to this.id.value,
            "title" to this.title?.value,
            "note" to this.note?.value,
            "startedAt" to this.startedAt,
            "endedAt" to this.endedAt,
        )

    companion object {
        fun start(
            ownerId: OwnerId,
            title: ClassSessionTitle?,
            note: ClassSessionNote?,
            now: Instant,
            active: ClassSession?,
        ): ClassSession {
            if (active != null) {
                throw FunctionalException(
                    ErrorCode.CLASS_SESSION_ALREADY_ACTIVE,
                    mapOf("activeSession" to active.toDetails()),
                )
            }
            return ClassSession(ClassSessionId.new(), ownerId, title, note, now)
        }
    }
}
