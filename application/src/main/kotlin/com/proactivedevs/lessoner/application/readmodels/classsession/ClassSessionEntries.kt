package com.proactivedevs.lessoner.application.readmodels.classsession

import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.entry.EntryCounts

data class ClassSessionEntries(
    val entries: List<TaggedEntry>,
    val counts: EntryCounts,
)
