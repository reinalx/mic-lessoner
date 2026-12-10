package com.proactivedevs.lessoner.apirest.metrics

import com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary.GetMetricsSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary.GetMetricsSummaryUseCase
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.LocalDate
import java.time.ZoneId

@WebMvcTest(controllers = [MetricsController::class])
@Import(MetricsRestMapperImpl::class, MetricsControllerTest.UseCases::class)
class MetricsControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var getMetricsSummaryUseCase: GetMetricsSummaryUseCase

    private val period = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
    private val comparisonPeriod = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
    private val query = GetMetricsSummaryQuery(period, comparisonPeriod, ZoneId.of("Europe/Madrid"))

    private val parameters =
        "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Europe/Madrid"

    @BeforeEach
    fun resetMocks() {
        clearMocks(getMetricsSummaryUseCase)
    }

    private fun givenSummary(
        current: PeriodCounts,
        previous: PeriodCounts,
    ) {
        every { getMetricsSummaryUseCase.execute(query) } returns
            MetricsSummary.of(period, comparisonPeriod, current, previous)
    }

    @Test
    fun getMetricsSummary_respondsOkWithBothPeriodsAndTheirChanges() {
        // Given
        givenSummary(PeriodCounts(14, 6, 4, 14), PeriodCounts(20, 0, 4, 20))

        // When / Then
        mockMvc.get("/api/metrics/summary?$parameters").andExpect {
            status { isOk() }
            jsonPath("$.period.from") { value("2026-12-01") }
            jsonPath("$.period.to") { value("2026-12-10") }
            jsonPath("$.period.days") { value(10) }
            jsonPath("$.comparisonPeriod.days") { value(30) }
            jsonPath("$.sameLength") { value(false) }
            jsonPath("$.current.errors") { value(14) }
            jsonPath("$.current.improvements") { value(6) }
            jsonPath("$.current.classes") { value(4) }
            jsonPath("$.current.errorsPerClass") { value(3.5) }
            jsonPath("$.current.errorsPerImprovement") { value(2.3) }
            jsonPath("$.previous.errorsPerClass") { value(5.0) }
            content { string(containsString("\"errorsPerImprovement\":null")) }
            jsonPath("$.changes.errorsPerClass.difference") { value(-1.5) }
            jsonPath("$.changes.errorsPerClass.trend") { value("BETTER") }
            content { string(containsString("\"errors\":{\"difference\":-6,\"trend\":null}")) }
            jsonPath("$.changes.improvements.difference") { value(6) }
            jsonPath("$.changes.classes.difference") { value(0) }
        }
    }

    @Test
    fun getMetricsSummary_withAnEmptyComparisonPeriod_respondsNullPreviousAndChanges() {
        // Given
        givenSummary(PeriodCounts(3, 0, 0, 0), PeriodCounts(0, 0, 0, 0))

        // When / Then
        mockMvc.get("/api/metrics/summary?$parameters").andExpect {
            status { isOk() }
            content { string(containsString("\"errorsPerClass\":null")) }
            content { string(containsString("\"previous\":null")) }
            content { string(containsString("\"changes\":null")) }
        }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "from=2026-12-12&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Europe/Madrid|to",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-30&compareTo=2026-11-21&timeZone=Europe/Madrid|compareTo",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=%2B01:00|timeZone",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Marte/Olympus|timeZone",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30|timeZone",
            "from=2026-12-01&to=2026-12-10&compareTo=2026-11-30&timeZone=Europe/Madrid|compareFrom",
            "from=hoy&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Europe/Madrid|from",
        ],
    )
    fun getMetricsSummary_withAnInvalidParameter_respondsBadRequestOnIt(
        invalidParameters: String,
        field: String,
    ) {
        // When / Then
        mockMvc.get("/api/metrics/summary?$invalidParameters").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value(field) }
        }
        verify(exactly = 0) { getMetricsSummaryUseCase.execute(any()) }
    }

    @TestConfiguration
    class UseCases {
        @Bean
        fun getMetricsSummaryUseCase(): GetMetricsSummaryUseCase = mockk()
    }
}
