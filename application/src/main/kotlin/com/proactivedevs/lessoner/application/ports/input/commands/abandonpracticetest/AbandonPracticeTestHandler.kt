package com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class AbandonPracticeTestHandler(
    private val practiceRepository: PracticeRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : AbandonPracticeTestUseCase {
    @Transactional
    override fun execute(command: AbandonPracticeTestCommand): PracticeTest {
        val test =
            this.practiceRepository.findTestForUpdate(this.currentOwner.get(), PracticeTestId(command.testId))
                ?: throw FunctionalException(ErrorCode.PRACTICE_TEST_NOT_FOUND)
        val abandoned = test.abandon(this.clock.instant())
        if (abandoned != test) this.practiceRepository.saveTest(abandoned)
        return abandoned
    }
}
