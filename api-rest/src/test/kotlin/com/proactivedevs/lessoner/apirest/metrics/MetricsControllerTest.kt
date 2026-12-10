package com.proactivedevs.lessoner.apirest.metrics

import com.proactivedevs.lessoner.application.ports.input.queries.geterrorsbytag.GetErrorsByTagQuery
import com.proactivedevs.lessoner.application.ports.input.queries.geterrorsbytag.GetErrorsByTagUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricsevolution.GetMetricsEvolutionQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricsevolution.GetMetricsEvolutionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary.GetMetricsSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary.GetMetricsSummaryUseCase
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.ErrorsByTag
import com.proactivedevs.lessoner.domain.metrics.EvolutionGranularity
import com.proactivedevs.lessoner.domain.metrics.EvolutionPeriods
import com.proactivedevs.lessoner.domain.metrics.MetricsEvolution
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@WebMvcTest(controllers = [MetricsController::class])
@Import(MetricsRestMapperImpl::class, MetricsControllerTest.UseCases::class)
class MetricsControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var getMetricsSummaryUseCase: GetMetricsSummaryUseCase

    @Autowired
    private lateinit var getMetricsEvolutionUseCase: GetMetricsEvolutionUseCase

    @Autowired
    private lateinit var getErrorsByTagUseCase: GetErrorsByTagUseCase

    private val period = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
    private val comparisonPeriod = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
    private val query = GetMetricsSummaryQuery(period, comparisonPeriod, ZoneId.of("Europe/Madrid"))

    private val parameters =
        "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Europe/Madrid"

    private val evolutionParameters = "from=2026-12-01&to=2026-12-10&granularity=MONTH&timeZone=Europe/Madrid"

    @BeforeEach
    fun resetMocks() {
        clearMocks(getMetricsSummaryUseCase, getMetricsEvolutionUseCase, getErrorsByTagUseCase)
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

    private val grammar =
        Tag.create(OwnerId(UUID.randomUUID()), TagName.of("Gramática"), Instant.parse("2026-10-01T10:00:00Z"))

    private fun givenErrorsByTag(previous: TagErrorCounts?) {
        every {
            getErrorsByTagUseCase.execute(GetErrorsByTagQuery(period, comparisonPeriod, ZoneId.of("Europe/Madrid")))
        } returns
            ErrorsByTag.of(
                period = period,
                comparisonPeriod = comparisonPeriod,
                errors = 5,
                previousErrors = previous?.let { it.byTag.values.sum() + it.untagged },
                current = TagErrorCounts(mapOf(grammar.id to 3), 2),
                previous = previous,
                tags = listOf(grammar),
            )
    }

    @Test
    fun getErrorsByTag_respondsOkWithTheRankingAndTheHighlights() {
        // Given
        givenErrorsByTag(TagErrorCounts(mapOf(grammar.id to 8), 0))

        // When / Then
        mockMvc.get("/api/metrics/errors-by-tag?$parameters").andExpect {
            status { isOk() }
            jsonPath("$.period.days") { value(10) }
            jsonPath("$.comparisonPeriod.days") { value(30) }
            jsonPath("$.errors") { value(5) }
            jsonPath("$.previousErrors") { value(8) }
            jsonPath("$.tags[0].tag.id") { value(grammar.id.value.toString()) }
            jsonPath("$.tags[0].tag.name") { value("Gramática") }
            jsonPath("$.tags[0].errors") { value(3) }
            jsonPath("$.tags[0].previousErrors") { value(8) }
            jsonPath("$.tags[0].trend") { value("DOWN") }
            content { string(containsString("\"tag\":null")) }
            jsonPath("$.tags[1].trend") { value("NEW") }
            jsonPath("$.mostErrors.length()") { value(1) }
            jsonPath("$.mostImproved[0].tag.name") { value("Gramática") }
        }
    }

    @Test
    fun getErrorsByTag_withNothingToCompareWith_respondsNullPreviousAndTrends() {
        // Given
        givenErrorsByTag(previous = null)

        // When / Then
        mockMvc.get("/api/metrics/errors-by-tag?$parameters").andExpect {
            status { isOk() }
            content { string(containsString("\"previousErrors\":null")) }
            content { string(containsString("\"trend\":null")) }
            jsonPath("$.mostImproved") { isEmpty() }
        }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "from=2026-12-12&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=Europe/Madrid|to",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-30&compareTo=2026-11-21&timeZone=Europe/Madrid|compareTo",
            "from=2026-12-01&to=2026-12-10&compareFrom=2026-11-01&compareTo=2026-11-30&timeZone=%2B01:00|timeZone",
        ],
    )
    fun getErrorsByTag_withAnInvalidParameter_respondsBadRequestOnIt(
        invalidParameters: String,
        field: String,
    ) {
        // When / Then
        mockMvc.get("/api/metrics/errors-by-tag?$invalidParameters").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value(field) }
        }
        verify(exactly = 0) { getErrorsByTagUseCase.execute(any()) }
    }

    private fun givenEvolution(countsByIndex: Map<Int, PeriodCounts>) {
        val today = LocalDate.of(2026, 12, 10)
        val granularity = EvolutionGranularity.MONTH
        every {
            getMetricsEvolutionUseCase.execute(
                GetMetricsEvolutionQuery(period, granularity, ZoneId.of("Europe/Madrid")),
            )
        } returns
            MetricsEvolution.of(
                granularity = granularity,
                counted =
                    EvolutionPeriods.endingAt(today, granularity).mapIndexed { index, month ->
                        month to (countsByIndex[index] ?: PeriodCounts(0, 0, 0, 0))
                    },
                selection = period,
                today = today,
                firstActivity = LocalDate.of(2026, 9, 1),
            )
    }

    @Test
    fun getMetricsEvolution_respondsOkWithTheSeriesAndItsTrend() {
        // Given
        givenEvolution(mapOf(8 to PeriodCounts(58, 0, 10, 58), 10 to PeriodCounts(43, 4, 10, 43)))

        // When / Then
        mockMvc.get("/api/metrics/evolution?$evolutionParameters").andExpect {
            status { isOk() }
            jsonPath("$.granularity") { value("MONTH") }
            jsonPath("$.periods.length()") { value(4) }
            jsonPath("$.periods[0].period.from") { value("2026-09-01") }
            jsonPath("$.periods[0].period.days") { value(30) }
            jsonPath("$.periods[0].metrics.errorsPerClass") { value(5.8) }
            jsonPath("$.periods[0].block") { value("PREVIOUS") }
            jsonPath("$.periods[2].metrics.improvements") { value(4) }
            jsonPath("$.periods[2].block") { value("RECENT") }
            jsonPath("$.periods[2].comparison.period.from") { value("2026-09-01") }
            jsonPath("$.periods[2].comparison.errorsPerClass") { value(5.8) }
            jsonPath("$.periods[2].comparison.difference") { value(-1.5) }
            jsonPath("$.periods[2].comparison.trend") { value("BETTER") }
            jsonPath("$.periods[3].inProgress") { value(true) }
            jsonPath("$.periods[3].inSelection") { value(true) }
            content { string(containsString("\"comparison\":null")) }
            jsonPath("$.trend.recent.period.from") { value("2026-10-01") }
            jsonPath("$.trend.recent.classes") { value(10) }
            jsonPath("$.trend.recent.errorsPerClass") { value(4.3) }
            jsonPath("$.trend.previous.errorsPerClass") { value(5.8) }
            jsonPath("$.trend.difference") { value(-1.5) }
            jsonPath("$.trend.trend") { value("BETTER") }
        }
    }

    @Test
    fun getMetricsEvolution_withoutClasses_respondsNullBlocksAndVerdicts() {
        // Given
        givenEvolution(emptyMap())

        // When / Then
        mockMvc.get("/api/metrics/evolution?$evolutionParameters").andExpect {
            status { isOk() }
            content { string(containsString("\"errorsPerClass\":null")) }
            content { string(containsString("\"comparison\":null")) }
            content { string(containsString("\"difference\":null,\"trend\":null")) }
        }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "from=2026-12-12&to=2026-12-10&granularity=WEEK&timeZone=Europe/Madrid|to",
            "from=2026-12-01&to=2026-12-10&granularity=DAY&timeZone=Europe/Madrid|granularity",
            "from=2026-12-01&to=2026-12-10&timeZone=Europe/Madrid|granularity",
            "from=2026-12-01&to=2026-12-10&granularity=WEEK&timeZone=%2B01:00|timeZone",
            "from=2026-12-01&to=2026-12-10&granularity=WEEK|timeZone",
            "to=2026-12-10&granularity=WEEK&timeZone=Europe/Madrid|from",
            "from=2026-12-01&to=hoy&granularity=WEEK&timeZone=Europe/Madrid|to",
        ],
    )
    fun getMetricsEvolution_withAnInvalidParameter_respondsBadRequestOnIt(
        invalidParameters: String,
        field: String,
    ) {
        // When / Then
        mockMvc.get("/api/metrics/evolution?$invalidParameters").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value(field) }
        }
        verify(exactly = 0) { getMetricsEvolutionUseCase.execute(any()) }
    }

    @TestConfiguration
    class UseCases {
        @Bean
        fun getMetricsEvolutionUseCase(): GetMetricsEvolutionUseCase = mockk()

        @Bean
        fun getMetricsSummaryUseCase(): GetMetricsSummaryUseCase = mockk()

        @Bean
        fun getErrorsByTagUseCase(): GetErrorsByTagUseCase = mockk()
    }
}
