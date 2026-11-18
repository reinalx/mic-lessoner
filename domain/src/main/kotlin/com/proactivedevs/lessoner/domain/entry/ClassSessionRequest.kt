package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId

sealed interface ClassSessionRequest {
    data object Unspecified : ClassSessionRequest

    data object NoClass : ClassSessionRequest

    data class Of(
        val id: ClassSessionId,
    ) : ClassSessionRequest

    fun fingerprintPart(): String? =
        when (this) {
            Unspecified -> null
            NoClass -> "classSession:none"
            is Of -> "classSession:${this.id.value}"
        }

    fun ensureAllowedWith(active: ClassSession?) {
        if (active == null || this == Unspecified || this == Of(active.id)) return
        throw active.alreadyActiveError()
    }

    fun toChange(): ClassSessionChange =
        when (this) {
            Unspecified -> ClassSessionChange.Keep
            NoClass -> ClassSessionChange.MoveTo(null)
            is Of -> ClassSessionChange.MoveTo(this.id)
        }
}
