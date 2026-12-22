package com.proactivedevs.lessoner.application.practice

import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.stereotype.Component
import java.time.Clock

/** Keeps the review in progress consistent with the entries that change under it. */
@Component
class PracticeInvalidation(
    private val practiceRepository: PracticeRepository,
    private val clock: Clock,
) {
    /** Has to be taken before locking the entry, the same order as answering a question. */
    fun lock(ownerId: OwnerId) {
        this.practiceRepository.lockOwner(ownerId)
    }

    fun skip(
        ownerId: OwnerId,
        entryId: EntryId,
    ) {
        val test = this.practiceRepository.findTestInProgressForUpdate(ownerId) ?: return
        val skipped = test.skip(entryId, this.clock.instant())
        when {
            skipped.isEmpty -> this.practiceRepository.deleteTest(test.id)
            skipped != test -> this.practiceRepository.saveTest(skipped)
        }
    }

    /** The entry becomes new again: its questions are skipped and its review state forgotten. */
    fun forget(
        ownerId: OwnerId,
        entryId: EntryId,
    ) {
        skip(ownerId, entryId)
        this.practiceRepository.deleteReviewItem(ownerId, entryId)
    }
}
