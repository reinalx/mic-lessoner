package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant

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
        check(isActive) { "The class session has already finished" }
        return copy(endedAt = now)
    }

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
