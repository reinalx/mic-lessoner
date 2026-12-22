package com.proactivedevs.lessoner.infrastructure.postgresql.entities

data class GapJson(
    var answer: String = "",
    var said: String = "",
    var options: List<String> = emptyList(),
)

/** Stored as JSONB; [kind] tells which of the other fields apply. */
data class ExerciseJson(
    var kind: String = "",
    var sentences: List<String> = emptyList(),
    var correctIndex: Int = 0,
    var parts: List<String> = emptyList(),
    var gaps: List<GapJson> = emptyList(),
    var mode: String? = null,
)
