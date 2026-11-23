package com.proactivedevs.lessoner.application.readmodels.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession

data class EntryDetail(
    val tagged: TaggedEntry,
    val classSession: ClassSession?,
)
