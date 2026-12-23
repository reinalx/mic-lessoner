package com.proactivedevs.lessoner.application.ports.input.queries.getpracticeprogress

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.readmodels.practice.LevelEntries
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeProgress
import com.proactivedevs.lessoner.domain.practice.PracticeResults
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class GetPracticeProgressHandler(
    private val practiceRepository: PracticeRepository,
    private val currentOwner: CurrentOwner,
) : GetPracticeProgressUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetPracticeProgressQuery): PracticeProgress {
        val ownerId = this.currentOwner.get()
        val entries = this.practiceRepository.countByLevel(ownerId)
        val tests = this.practiceRepository.countPastTests(ownerId)
        val struggling = this.practiceRepository.findStrugglingEntries(ownerId, 0, TOP)
        return PracticeProgress(
            newEntries = entries.newEntries,
            levels = ReviewLevel.ALL.map { LevelEntries(it, entries.levels[it] ?: 0) },
            masteredEntries = entries.masteredEntries,
            results =
                PracticeResults.of(
                    tests.completed,
                    this.practiceRepository.findLastCompletedTests(ownerId, PracticeResults.LAST_TESTS),
                ),
            strugglingEntries = struggling.totalElements.toInt(),
            topStruggling = struggling.items,
            finishedTests = tests.total,
            lastTests = this.practiceRepository.findPastTests(ownerId, 0, TOP).items,
        )
    }

    private companion object {
        const val TOP = 3
    }
}
