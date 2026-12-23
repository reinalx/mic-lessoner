package com.proactivedevs.lessoner.application.readmodels.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.practice.MemoryState

data class EntryDetail(
    val tagged: TaggedEntry,
    val classSession: ClassSession?,
    val review: MemoryState?,
)
