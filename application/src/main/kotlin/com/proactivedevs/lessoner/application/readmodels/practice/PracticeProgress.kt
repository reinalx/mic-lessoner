package com.proactivedevs.lessoner.application.readmodels.practice

import com.proactivedevs.lessoner.domain.practice.PracticeEntry
import com.proactivedevs.lessoner.domain.practice.PracticeResults
import com.proactivedevs.lessoner.domain.practice.PracticeTestOverview
import com.proactivedevs.lessoner.domain.practice.ReviewLevel

data class LevelEntries(
    val level: ReviewLevel,
    val entries: Int,
)

data class PracticeProgress(
    val newEntries: Int,
    val levels: List<LevelEntries>,
    val masteredEntries: Int,
    val results: PracticeResults?,
    val strugglingEntries: Int,
    val topStruggling: List<PracticeEntry>,
    val finishedTests: Int,
    val lastTests: List<PracticeTestOverview>,
)
