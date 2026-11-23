package com.proactivedevs.lessoner.domain.entry

data class EntryCounts(
    val errors: Int,
    val improvements: Int,
) {
    companion object {
        fun of(entries: List<Entry>): EntryCounts =
            EntryCounts(
                errors = entries.count { it.type == EntryType.ERROR },
                improvements = entries.count { it.type == EntryType.IMPROVEMENT },
            )
    }
}
