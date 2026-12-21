package com.proactivedevs.lessoner.application.ports.output.practice

import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import java.time.Instant
import java.time.ZoneId

interface PracticeRepository {
    fun countReviews(
        ownerId: OwnerId,
        endOfToday: Instant,
    ): ReviewCounts

    fun nextReview(
        ownerId: OwnerId,
        endOfToday: Instant,
        zone: ZoneId,
    ): NextReview?

    fun findTestInProgress(ownerId: OwnerId): PracticeTestProgress?

    fun lastAnsweredAt(ownerId: OwnerId): Instant?

    fun firstEntryAt(ownerId: OwnerId): Instant?
}
