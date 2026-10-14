package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.entry.Entry

data class ClassSessionOverview(
    val session: ClassSession,
    val durationMinutes: Int,
    val stats: ClassEntryStats,
) {
    companion object {
        fun of(
            session: ClassSession,
            entries: List<Entry>,
        ): ClassSessionOverview {
            val durationMinutes = requireNotNull(session.durationMinutes()) { "The class session is in progress" }
            require(entries.all { it.classSessionId == session.id }) {
                "The entries must belong to the class session"
            }
            return ClassSessionOverview(session, durationMinutes, ClassEntryStats.of(entries))
        }
    }
}
