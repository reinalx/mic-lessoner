package com.proactivedevs.lessoner.application.ports.input.queries.listpracticeentries

enum class PracticeEntryFilter { STRUGGLING, MASTERED }

data class ListPracticeEntriesQuery(
    val filter: PracticeEntryFilter,
    val page: Int,
    val size: Int,
)
