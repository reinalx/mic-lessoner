package com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestResultDetail
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class GetPracticeTestResultHandler(
    private val practiceRepository: PracticeRepository,
    private val entryRepository: EntryRepository,
    private val currentOwner: CurrentOwner,
) : GetPracticeTestResultUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetPracticeTestResultQuery): PracticeTestResultDetail {
        val ownerId = this.currentOwner.get()
        val test =
            this.practiceRepository.findTest(ownerId, PracticeTestId(query.testId))
                ?: throw FunctionalException(ErrorCode.PRACTICE_TEST_NOT_FOUND)
        val result = test.result()
        val entryIds = result.answers.mapNotNull { it.entryId }
        return PracticeTestResultDetail(result, this.entryRepository.findExistingIds(ownerId, entryIds))
    }
}
