package com.proactivedevs.lessoner.application.readmodels.practice

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.practice.PracticeTestResult

data class PracticeTestResultDetail(
    val result: PracticeTestResult,
    val existingEntries: Set<EntryId>,
)
