package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.owner.OwnerId

data class ReviewItem(
    val entryId: EntryId,
    val ownerId: OwnerId,
    val memory: MemoryState,
)
