package com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class GetPracticeTestHandler(
    private val practiceRepository: PracticeRepository,
    private val currentOwner: CurrentOwner,
) : GetPracticeTestUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetPracticeTestQuery): PracticeTest =
        this.practiceRepository.findTest(this.currentOwner.get(), PracticeTestId(query.testId))
            ?: throw FunctionalException(ErrorCode.PRACTICE_TEST_NOT_FOUND)
}
