package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSessionId

sealed interface ClassSessionChange {
    data object Keep : ClassSessionChange

    data class MoveTo(
        val id: ClassSessionId?,
    ) : ClassSessionChange
}
