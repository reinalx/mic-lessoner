package com.proactivedevs.lessoner.application.ports.output.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSessionId

sealed interface ClassSessionFilter {
    data class Of(
        val classSessionId: ClassSessionId,
    ) : ClassSessionFilter

    data object None : ClassSessionFilter
}
