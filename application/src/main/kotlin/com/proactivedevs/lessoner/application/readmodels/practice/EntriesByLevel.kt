package com.proactivedevs.lessoner.application.readmodels.practice

import com.proactivedevs.lessoner.domain.practice.ReviewLevel

data class EntriesByLevel(
    val newEntries: Int,
    val levels: Map<ReviewLevel, Int>,
    val masteredEntries: Int,
)
