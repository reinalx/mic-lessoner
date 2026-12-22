package com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.practice.AnswerOutcome
import com.proactivedevs.lessoner.domain.practice.PracticeQuestionId
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class AnswerPracticeQuestionHandler(
    private val practiceRepository: PracticeRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : AnswerPracticeQuestionUseCase {
    @Transactional
    override fun execute(command: AnswerPracticeQuestionCommand): AnswerOutcome {
        val ownerId = this.currentOwner.get()
        this.practiceRepository.lockOwner(ownerId)
        val test =
            this.practiceRepository.findTestForUpdate(ownerId, PracticeTestId(command.testId))
                ?: throw FunctionalException(ErrorCode.PRACTICE_TEST_NOT_FOUND)
        val questionId = PracticeQuestionId(command.questionId)
        val entryId = test.questions.find { it.id == questionId }?.entryId
        val result =
            test.answer(
                questionId = questionId,
                step = command.step,
                response = command.response,
                elapsed = command.elapsed,
                memory = entryId?.let { this.practiceRepository.findReviewItem(ownerId, it)?.memory },
                now = this.clock.instant(),
            )
        if (result.test != test) this.practiceRepository.saveTest(result.test)
        result.memory?.let { memory ->
            entryId?.let { this.practiceRepository.saveReviewItem(ReviewItem(it, ownerId, memory)) }
        }
        return result
    }
}
