package com.proactivedevs.lessoner.domain.classsession

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts

data class ClassEntryStats(
    val counts: EntryCounts,
    val entryCount: Int,
    val pendingCount: Int,
) {
    companion object {
        fun of(entries: List<Entry>): ClassEntryStats =
            ClassEntryStats(
                counts = EntryCounts.of(entries),
                entryCount = entries.size,
                pendingCount = entries.count { it.isPending },
            )
    }
}
