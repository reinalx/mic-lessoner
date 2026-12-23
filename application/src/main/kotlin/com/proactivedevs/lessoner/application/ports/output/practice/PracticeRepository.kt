package com.proactivedevs.lessoner.application.ports.output.practice

import com.proactivedevs.lessoner.application.readmodels.practice.EntriesByLevel
import com.proactivedevs.lessoner.application.readmodels.practice.PastTestCounts
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeCandidate
import com.proactivedevs.lessoner.domain.practice.PracticeEntry
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestOverview
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.tag.TagId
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

    /** Serializes what changes the reviews of the owner until the transaction ends. */
    fun lockOwner(ownerId: OwnerId)

    /** Live entries never practiced or due before [endOfToday]. */
    fun findDueCandidates(
        ownerId: OwnerId,
        endOfToday: Instant,
    ): List<PracticeCandidate>

    /** Live entries with any of the tags. */
    fun findDistractorSources(
        ownerId: OwnerId,
        tagIds: Set<TagId>,
    ): List<Entry>

    fun findTest(
        ownerId: OwnerId,
        id: PracticeTestId,
    ): PracticeTest?

    fun findTestForUpdate(
        ownerId: OwnerId,
        id: PracticeTestId,
    ): PracticeTest?

    fun findTestInProgressForUpdate(ownerId: OwnerId): PracticeTest?

    fun saveTest(test: PracticeTest)

    fun deleteTest(id: PracticeTestId)

    fun findReviewItem(
        ownerId: OwnerId,
        entryId: EntryId,
    ): ReviewItem?

    fun saveReviewItem(item: ReviewItem)

    fun deleteReviewItem(
        ownerId: OwnerId,
        entryId: EntryId,
    )

    /** Live entries of the owner. */
    fun countByLevel(ownerId: OwnerId): EntriesByLevel

    fun countPastTests(ownerId: OwnerId): PastTestCounts

    /** Completed reviews and abandoned ones with some answer, most recent first. */
    fun findPastTests(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<PracticeTestOverview>

    fun findLastCompletedTests(
        ownerId: OwnerId,
        limit: Int,
    ): List<PracticeTestOverview>

    fun countPastTestsEndedBetween(
        ownerId: OwnerId,
        from: Instant,
        to: Instant,
    ): Long

    fun findStrugglingEntries(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<PracticeEntry>

    fun findMasteredEntries(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<PracticeEntry>
}
