package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryReviewDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryTypeDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerResultCorrectionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerResultDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeEntryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeEntryPageDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeExerciseDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeGapDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeLevelDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeMonthDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeProgressDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeProgressResultsDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryInProgressTestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryNextReviewDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestAnswerDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestCurrentQuestionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestOverviewDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestPageDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestResultDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.TextRangeDTO
import com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion.AnswerPracticeQuestionCommand
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeProgress
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestList
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestResultDetail
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.practice.AnswerOutcome
import com.proactivedevs.lessoner.domain.practice.AnsweredQuestion
import com.proactivedevs.lessoner.domain.practice.Correction
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeEntry
import com.proactivedevs.lessoner.domain.practice.PracticeSummary
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestOverview
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.Question
import com.proactivedevs.lessoner.domain.practice.QuestionState
import com.proactivedevs.lessoner.domain.practice.Step
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.time.Duration
import java.time.ZoneOffset
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class PracticeRestMapper {
    @Mapping(source = "counts.total", target = "totalEntries")
    @Mapping(source = "counts.due", target = "dueEntries")
    @Mapping(source = "counts.new", target = "newEntries")
    @Mapping(source = "counts.recall", target = "recallEntries")
    @Mapping(source = "counts.mastered", target = "masteredEntries")
    abstract fun toDto(summary: PracticeSummary): PracticeSummaryDTO

    @Mapping(source = "entries", target = "propertyEntries")
    abstract fun toDto(nextReview: NextReview): PracticeSummaryNextReviewDTO

    abstract fun toDto(progress: PracticeTestProgress): PracticeSummaryInProgressTestDTO

    fun toValue(id: PracticeTestId): UUID = id.value

    fun toCommand(
        testId: UUID,
        questionId: UUID,
        request: PracticeAnswerRequestDTO,
    ): AnswerPracticeQuestionCommand =
        AnswerPracticeQuestionCommand(
            testId = testId,
            questionId = questionId,
            step = Step.valueOf(request.step.value),
            response = request.response,
            elapsed = Duration.ofMillis(request.elapsedMs.toLong()),
        )

    fun toDto(test: PracticeTest): PracticeTestDTO =
        PracticeTestDTO(
            id = test.id.value,
            status = PracticeTestDTO.Status.valueOf(test.status.name),
            startedAt = test.startedAt.atOffset(ZoneOffset.UTC),
            questions = test.totalQuestions,
            answered = test.answeredQuestions,
            currentQuestion = test.currentQuestion?.let { toCurrentQuestion(it, test.numberOf(it)) },
        )

    fun toDto(result: AnswerOutcome): PracticeAnswerResultDTO =
        PracticeAnswerResultDTO(
            questionId = result.questionId.value,
            outcome = PracticeAnswerResultDTO.Outcome.valueOf(result.outcome.name),
            response = result.response,
            correction = result.correction?.let(::toCorrection),
            test = toDto(result.test),
        )

    fun toDto(detail: PracticeTestResultDetail): PracticeTestResultDTO {
        val result = detail.result
        return PracticeTestResultDTO(
            id = result.id.value,
            status = PracticeTestResultDTO.Status.valueOf(result.status.name),
            finishedAt = result.finishedAt.atOffset(ZoneOffset.UTC),
            questions = result.questions,
            answered = result.answered,
            correct = result.correct,
            correctWithHint = result.correctWithHint,
            wrong = result.wrong,
            scorePercentage = result.scorePercentage,
            perfect = result.perfect,
            elapsedMs = result.elapsed.toMillis(),
            answers = result.answers.map { toAnswer(it, detail.existingEntries) },
        )
    }

    fun toDto(progress: PracticeProgress): PracticeProgressDTO =
        PracticeProgressDTO(
            newEntries = progress.newEntries,
            levels = progress.levels.map { PracticeLevelDTO(it.level.value, it.entries) },
            masteredEntries = progress.masteredEntries,
            results =
                progress.results?.let {
                    PracticeProgressResultsDTO(it.completedTests, it.scorePercentage, it.tests.map(::toOverview))
                },
            strugglingEntries = progress.strugglingEntries,
            topStruggling = progress.topStruggling.map(::toEntry),
            finishedTests = progress.finishedTests,
            lastTests = progress.lastTests.map(::toOverview),
        )

    fun toDto(list: PracticeTestList): PracticeTestPageDTO =
        PracticeTestPageDTO(
            items = list.page.items.map(::toOverview),
            months = list.months.map { PracticeMonthDTO(it.month.toString(), it.testCount) },
            abandonedTests = list.abandonedTests,
            page = list.page.page,
            propertySize = list.page.size,
            totalElements = list.page.totalElements,
            totalPages = list.page.totalPages,
        )

    fun toDto(page: SearchResult<PracticeEntry>): PracticeEntryPageDTO =
        PracticeEntryPageDTO(
            items = page.items.map(::toEntry),
            page = page.page,
            propertySize = page.size,
            totalElements = page.totalElements,
            totalPages = page.totalPages,
        )

    private fun toOverview(test: PracticeTestOverview): PracticeTestOverviewDTO =
        PracticeTestOverviewDTO(
            id = test.id.value,
            status = PracticeTestOverviewDTO.Status.valueOf(test.status.name),
            finishedAt = test.finishedAt.atOffset(ZoneOffset.UTC),
            questions = test.questions,
            answered = test.answered,
            scorePercentage = test.scorePercentage,
            elapsedMs = test.elapsed.toMillis(),
        )

    private fun toEntry(entry: PracticeEntry): PracticeEntryDTO =
        PracticeEntryDTO(
            entryId = entry.entryId.value,
            sentence = entry.sentence,
            changes = entry.changes.map(::toRange),
            review = toReview(entry.memory),
        )

    private fun toReview(memory: MemoryState): EntryReviewDTO =
        EntryReviewDTO(
            level = memory.level.value,
            mastered = memory.mastered,
            dueAt = memory.dueAt.atOffset(ZoneOffset.UTC),
            masteredAt = memory.masteredAt?.atOffset(ZoneOffset.UTC),
            correctAnswers = memory.hits,
            wrongAnswers = memory.lapses,
        )

    private fun toAnswer(
        answer: AnsweredQuestion,
        existingEntries: Set<EntryId>,
    ): PracticeTestAnswerDTO =
        PracticeTestAnswerDTO(
            questionId = answer.questionId.value,
            entryId = answer.entryId?.takeIf { it in existingEntries }?.value,
            entryType = EntryTypeDTO.valueOf(answer.entryType.name),
            grade = PracticeTestAnswerDTO.Grade.valueOf(answer.grade.name),
            response = answer.response,
            sentence = answer.sentence,
            changes = answer.changes.map(::toRange),
            mastered = answer.mastered,
            restarted = answer.restarted,
        )

    private fun toRange(range: TextRange): TextRangeDTO = TextRangeDTO(range.start, range.end)

    private fun toCurrentQuestion(
        question: Question,
        number: Int,
    ): PracticeTestCurrentQuestionDTO =
        PracticeTestCurrentQuestionDTO(
            id = question.id.value,
            number = number,
            entryType = EntryTypeDTO.valueOf(question.snapshot.type.name),
            state = PracticeTestCurrentQuestionDTO.State.valueOf(question.state.name),
            writtenAttempt = question.writtenAttempt.takeIf { question.state == QuestionState.WRITE_FAILED },
            exercise = toExercise(question),
        )

    private fun toExercise(question: Question): PracticeExerciseDTO =
        when (val exercise = question.exercise) {
            is Exercise.ChooseCorrect ->
                PracticeExerciseDTO(
                    kind = PracticeExerciseDTO.Kind.CHOOSE_CORRECT,
                    sentences = exercise.sentences,
                    mode = null,
                    parts = emptyList(),
                    gaps = emptyList(),
                )
            is Exercise.FillGap -> {
                // The options are the hint: they are not sent until the writing has failed
                val hidden = exercise.mode == GapMode.WRITE && question.state == QuestionState.PENDING
                PracticeExerciseDTO(
                    kind = PracticeExerciseDTO.Kind.FILL_GAP,
                    sentences = emptyList(),
                    mode = PracticeExerciseDTO.Mode.valueOf(exercise.mode.name),
                    parts = exercise.parts,
                    gaps = exercise.gaps.map { PracticeGapDTO(it.options.takeUnless { _ -> hidden }) },
                )
            }
        }

    private fun toCorrection(correction: Correction): PracticeAnswerResultCorrectionDTO =
        PracticeAnswerResultCorrectionDTO(
            sentence = correction.sentence,
            changes = correction.changes.map(::toRange),
            answer = correction.answer,
            explanation = correction.explanation,
        )
}
