package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryUseCase
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeSummary
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@WebMvcTest(controllers = [PracticeController::class])
@Import(PracticeRestMapperImpl::class, PracticeControllerTest.UseCases::class)
class PracticeControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var getPracticeSummaryUseCase: GetPracticeSummaryUseCase

    private val query = GetPracticeSummaryQuery(ZoneId.of("Europe/Madrid"))
    private val testId = UUID.randomUUID()

    @BeforeEach
    fun resetMocks() {
        clearMocks(getPracticeSummaryUseCase)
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

    @TestConfiguration
    class UseCases {
        @Bean
        fun getPracticeSummaryUseCase(): GetPracticeSummaryUseCase = mockk()
    }
}
