package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest.AbandonPracticeTestCommand
import com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest.AbandonPracticeTestUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion.AnswerPracticeQuestionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion.AnswerPracticeQuestionUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartPracticeTestCommand
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartPracticeTestUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartedPracticeTest
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest.GetPracticeTestQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest.GetPracticeTestUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult.GetPracticeTestResultQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult.GetPracticeTestResultUseCase
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestResultDetail
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeSummary
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.QuestionDraft
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import com.proactivedevs.lessoner.domain.practice.Step
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random

@WebMvcTest(controllers = [PracticeController::class])
@Import(PracticeRestMapperImpl::class, PracticeControllerTest.UseCases::class)
class PracticeControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var getPracticeSummaryUseCase: GetPracticeSummaryUseCase

    @Autowired
    private lateinit var startPracticeTestUseCase: StartPracticeTestUseCase

    @Autowired
    private lateinit var getPracticeTestUseCase: GetPracticeTestUseCase

    @Autowired
    private lateinit var answerPracticeQuestionUseCase: AnswerPracticeQuestionUseCase

    @Autowired
    private lateinit var abandonPracticeTestUseCase: AbandonPracticeTestUseCase

    @Autowired
    private lateinit var getPracticeTestResultUseCase: GetPracticeTestResultUseCase

    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-12-10T17:00:00Z")
    private val query = GetPracticeSummaryQuery(ZoneId.of("Europe/Madrid"))
    private val testId = UUID.randomUUID()

    @BeforeEach
    fun resetMocks() {
        clearMocks(
            getPracticeSummaryUseCase,
            startPracticeTestUseCase,
            getPracticeTestUseCase,
            answerPracticeQuestionUseCase,
            abandonPracticeTestUseCase,
            getPracticeTestResultUseCase,
        )
    }

    @Test
    fun getPracticeSummary_respondsOkWithTheCountsTheReminderAndTheTestInProgress() {
        // Given
        every { getPracticeSummaryUseCase.execute(query) } returns
            PracticeSummary.of(
                counts = ReviewCounts(total = 30, new = 6, recall = 12, mastered = 9),
                finishedClassesSinceLastPractice = 2,
                classInProgress = false,
                nextReview = null,
                inProgressTest = PracticeTestProgress(PracticeTestId(testId), 7, 20),
            )

        // When / Then
        mockMvc.get("/api/practice/summary?timeZone=Europe/Madrid").andExpect {
            status { isOk() }
            jsonPath("$.totalEntries") { value(30) }
            jsonPath("$.dueEntries") { value(18) }
            jsonPath("$.newEntries") { value(6) }
            jsonPath("$.recallEntries") { value(12) }
            jsonPath("$.masteredEntries") { value(9) }
            jsonPath("$.finishedClassesSinceLastPractice") { value(2) }
            jsonPath("$.reminder") { value(true) }
            content { string(containsString("\"nextReview\":null")) }
            jsonPath("$.inProgressTest.id") { value(testId.toString()) }
            jsonPath("$.inProgressTest.answered") { value(7) }
            jsonPath("$.inProgressTest.questions") { value(20) }
        }
    }

    @Test
    fun getPracticeSummary_whenUpToDate_respondsTheNextReviewAndNoTestInProgress() {
        // Given
        every { getPracticeSummaryUseCase.execute(query) } returns
            PracticeSummary.of(
                counts = ReviewCounts(total = 8, new = 0, recall = 0, mastered = 2),
                finishedClassesSinceLastPractice = 0,
                classInProgress = false,
                nextReview = NextReview(LocalDate.of(2026, 12, 17), 5),
                inProgressTest = null,
            )

        // When / Then
        mockMvc.get("/api/practice/summary?timeZone=Europe/Madrid").andExpect {
            status { isOk() }
            jsonPath("$.reminder") { value(false) }
            jsonPath("$.nextReview.date") { value("2026-12-17") }
            jsonPath("$.nextReview.entries") { value(5) }
            content { string(containsString("\"inProgressTest\":null")) }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "?timeZone=%2B01:00", "?timeZone=Marte/Olympus"])
    fun getPracticeSummary_withAMissingOrInvalidTimeZone_respondsBadRequestOnIt(parameters: String) {
        // When / Then
        mockMvc.get("/api/practice/summary$parameters").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value("timeZone") }
        }
        verify(exactly = 0) { getPracticeSummaryUseCase.execute(any()) }
    }

    private fun entry(
        original: String,
        corrected: String,
    ) = Entry.register(owner, EntryText.of(original), EntryText.of(corrected), null, emptySet(), null, now)

    private fun practiceTest(
        mode: GapMode = GapMode.CHOICE,
        entry: Entry = entry("Yesterday I have gone to the shop.", "Yesterday I went to the shop."),
    ) = PracticeTest.prepare(
        owner,
        listOf(QuestionDraft(entry, ExerciseFactory.create(entry, emptyList(), mode, Random(1)))),
        now,
    )

    private fun startTest() =
        mockMvc.post("/api/practice/tests") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"timeZone": "Europe/Madrid"}"""
        }

    @ParameterizedTest
    @CsvSource("true,201", "false,200")
    fun startPracticeTest_respondsCreatedOnlyWhenItIsNew(
        created: Boolean,
        expected: Int,
    ) {
        // Given
        val test = practiceTest()
        every { startPracticeTestUseCase.execute(StartPracticeTestCommand(ZoneId.of("Europe/Madrid"))) } returns
            StartedPracticeTest(test, created)

        // When / Then
        startTest().andExpect {
            status { isEqualTo(expected) }
            jsonPath("$.id") { value(test.id.value.toString()) }
            jsonPath("$.status") { value("IN_PROGRESS") }
            jsonPath("$.questions") { value(1) }
            jsonPath("$.answered") { value(0) }
            jsonPath("$.currentQuestion.number") { value(1) }
            jsonPath("$.currentQuestion.entryType") { value("ERROR") }
            jsonPath("$.currentQuestion.state") { value("PENDING") }
            content { string(containsString("\"writtenAttempt\":null")) }
            jsonPath("$.currentQuestion.exercise.kind") { value("FILL_GAP") }
            jsonPath("$.currentQuestion.exercise.mode") { value("CHOICE") }
            jsonPath("$.currentQuestion.exercise.sentences") { isEmpty() }
            jsonPath("$.currentQuestion.exercise.parts[0]") { value("Yesterday I ") }
            jsonPath("$.currentQuestion.exercise.gaps[0].options.length()") { value(2) }
        }
    }

    @Test
    fun startPracticeTest_withAnInvalidTimeZone_respondsBadRequestOnIt() {
        mockMvc
            .post("/api/practice/tests") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"timeZone": "Marte/Olympus"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors[0].field") { value("timeZone") }
            }
        verify(exactly = 0) { startPracticeTestUseCase.execute(any()) }
    }

    @Test
    fun getPracticeTest_ofAPendingWriting_doesNotSendTheOptions() {
        val test = practiceTest(GapMode.WRITE)
        every { getPracticeTestUseCase.execute(GetPracticeTestQuery(test.id.value)) } returns test

        mockMvc.get("/api/practice/tests/${test.id.value}").andExpect {
            status { isOk() }
            jsonPath("$.currentQuestion.exercise.mode") { value("WRITE") }
            content { string(containsString("\"options\":null")) }
        }
    }

    @Test
    fun getPracticeTest_ofAChooseQuestion_sendsBothSentences() {
        val test = practiceTest(entry = entry("I am agree.", "I agree."))
        every { getPracticeTestUseCase.execute(GetPracticeTestQuery(test.id.value)) } returns test

        mockMvc.get("/api/practice/tests/${test.id.value}").andExpect {
            jsonPath("$.currentQuestion.exercise.kind") { value("CHOOSE_CORRECT") }
            jsonPath("$.currentQuestion.exercise.sentences.length()") { value(2) }
            jsonPath("$.currentQuestion.exercise.gaps") { isEmpty() }
            content { string(containsString("\"mode\":null")) }
        }
    }

    private fun answer(
        test: PracticeTest,
        body: String,
    ) = mockMvc.post("/api/practice/tests/${test.id.value}/questions/${test.questions[0].id.value}/answers") {
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun answerPracticeQuestion_whenTheWritingFails_respondsRetryWithTheOptionsAndNoCorrection() {
        val test = practiceTest(GapMode.WRITE)
        val outcome =
            test.answer(test.questions[0].id, Step.WRITE, listOf("goed"), Duration.ofMillis(900), null, now)
        every {
            answerPracticeQuestionUseCase.execute(
                AnswerPracticeQuestionCommand(
                    test.id.value,
                    test.questions[0].id.value,
                    Step.WRITE,
                    listOf("goed"),
                    Duration.ofMillis(900),
                ),
            )
        } returns outcome

        answer(test, """{"step": "WRITE", "response": ["goed"], "elapsedMs": 900}""").andExpect {
            status { isOk() }
            jsonPath("$.outcome") { value("RETRY") }
            content { string(containsString("\"correction\":null")) }
            jsonPath("$.test.currentQuestion.state") { value("WRITE_FAILED") }
            jsonPath("$.test.currentQuestion.writtenAttempt[0]") { value("goed") }
            jsonPath("$.test.currentQuestion.exercise.gaps[0].options.length()") { value(2) }
        }
    }

    @Test
    fun answerPracticeQuestion_whenItCloses_respondsTheCorrectionWithItsChanges() {
        val test = practiceTest()
        every { answerPracticeQuestionUseCase.execute(any()) } returns
            test.answer(test.questions[0].id, Step.CHOOSE, listOf("went"), Duration.ZERO, null, now)

        answer(test, """{"step": "CHOOSE", "response": ["went"], "elapsedMs": 10}""").andExpect {
            jsonPath("$.outcome") { value("CORRECT") }
            jsonPath("$.response[0]") { value("went") }
            jsonPath("$.correction.sentence") { value("Yesterday I went to the shop.") }
            jsonPath("$.correction.changes[0].start") { value(12) }
            jsonPath("$.correction.changes[0].end") { value(16) }
            jsonPath("$.correction.answer[0]") { value("went") }
            content { string(containsString("\"explanation\":null")) }
            jsonPath("$.test.status") { value("COMPLETED") }
            content { string(containsString("\"currentQuestion\":null")) }
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"step": "CHOOSE", "response": ["a", "b", "c"], "elapsedMs": 1}""",
            """{"step": "CHOOSE", "response": ["a"], "elapsedMs": -1}""",
            """{"step": "CHOOSE", "response": ["a"], "elapsedMs": 3600001}""",
            """{"step": "GUESS", "response": ["a"], "elapsedMs": 1}""",
            """{"step": "CHOOSE", "elapsedMs": 1}""",
        ],
    )
    fun answerPracticeQuestion_withAnInvalidRequest_respondsBadRequest(body: String) {
        answer(practiceTest(), body).andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
        }
        verify(exactly = 0) { answerPracticeQuestionUseCase.execute(any()) }
    }

    @Test
    fun abandonPracticeTest_respondsTheAbandonedTest() {
        val test = practiceTest().abandon(now)
        every { abandonPracticeTestUseCase.execute(AbandonPracticeTestCommand(test.id.value)) } returns test

        mockMvc.post("/api/practice/tests/${test.id.value}/abandon").andExpect {
            status { isOk() }
            jsonPath("$.status") { value("ABANDONED") }
            jsonPath("$.startedAt") { value("2026-12-10T17:00:00Z") }
        }
    }

    @Test
    fun getPracticeTestResult_respondsTheTotalsAndEveryAnswer() {
        val kept = entry("I am agree with you.", "I agree with you.")
        val deleted = entry("Yesterday I have gone to the shop.", "Yesterday I went to the shop.")
        var test =
            PracticeTest.prepare(
                owner,
                listOf(kept, deleted).map {
                    QuestionDraft(it, ExerciseFactory.create(it, emptyList(), GapMode.CHOICE, Random(1)))
                },
                now,
            )
        test.questions.forEach { question ->
            val response =
                when (val exercise = question.exercise) {
                    is Exercise.ChooseCorrect -> listOf(exercise.sentences[exercise.correctIndex])
                    is Exercise.FillGap -> exercise.gaps.map { it.answer }
                }
            test = test.answer(question.id, Step.CHOOSE, response, Duration.ofMillis(5_000), null, now).test
        }
        every { getPracticeTestResultUseCase.execute(GetPracticeTestResultQuery(test.id.value)) } returns
            PracticeTestResultDetail(test.result(), setOf(checkNotNull(kept.id)))

        mockMvc.get("/api/practice/tests/${test.id.value}/result").andExpect {
            status { isOk() }
            jsonPath("$.id") { value(test.id.value.toString()) }
            jsonPath("$.status") { value("COMPLETED") }
            jsonPath("$.finishedAt") { value("2026-12-10T17:00:00Z") }
            jsonPath("$.questions") { value(2) }
            jsonPath("$.answered") { value(2) }
            jsonPath("$.correct") { value(2) }
            jsonPath("$.correctWithHint") { value(0) }
            jsonPath("$.wrong") { value(0) }
            jsonPath("$.scorePercentage") { value(100) }
            jsonPath("$.perfect") { value(true) }
            jsonPath("$.elapsedMs") { value(10_000) }
            jsonPath("$.answers[0].questionId") {
                value(
                    test.questions[0]
                        .id.value
                        .toString(),
                )
            }
            jsonPath("$.answers[0].entryId") { value(kept.id.value.toString()) }
            jsonPath("$.answers[0].entryType") { value("ERROR") }
            jsonPath("$.answers[0].grade") { value("CORRECT") }
            jsonPath("$.answers[0].sentence") { value("I agree with you.") }
            jsonPath("$.answers[0].mastered") { value(false) }
            jsonPath("$.answers[0].restarted") { value(false) }
            jsonPath("$.answers[1].entryId") { value(null) }
            jsonPath("$.answers[1].response[0]") { value("went") }
            jsonPath("$.answers[1].changes[0].start") { value(12) }
            jsonPath("$.answers[1].changes[0].end") { value(16) }
            content { string(containsString("\"entryId\":null")) }
        }
    }

    @ParameterizedTest
    @CsvSource("PRACTICE_TEST_NOT_FOUND", "PRACTICE_RESULT_NOT_FOUND")
    fun getPracticeTestResult_withoutReviewOrResult_respondsNotFound(code: ErrorCode) {
        every { getPracticeTestResultUseCase.execute(GetPracticeTestResultQuery(testId)) } throws
            FunctionalException(code)

        mockMvc.get("/api/practice/tests/$testId/result").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(code.code) }
        }
    }

    @TestConfiguration
    class UseCases {
        @Bean
        fun getPracticeSummaryUseCase(): GetPracticeSummaryUseCase = mockk()

        @Bean
        fun startPracticeTestUseCase(): StartPracticeTestUseCase = mockk()

        @Bean
        fun getPracticeTestUseCase(): GetPracticeTestUseCase = mockk()

        @Bean
        fun answerPracticeQuestionUseCase(): AnswerPracticeQuestionUseCase = mockk()

        @Bean
        fun abandonPracticeTestUseCase(): AbandonPracticeTestUseCase = mockk()

        @Bean
        fun getPracticeTestResultUseCase(): GetPracticeTestResultUseCase = mockk()
    }
}
