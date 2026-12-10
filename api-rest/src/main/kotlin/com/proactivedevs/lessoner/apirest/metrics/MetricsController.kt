package com.proactivedevs.lessoner.apirest.metrics

import com.proactivedevs.lessoner.apigenerator.openapi.api.MetricsApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.MetricsSummaryDTO
import com.proactivedevs.lessoner.apirest.errors.InvalidRequestParameterException
import com.proactivedevs.lessoner.apirest.parameters.regionZone
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary.GetMetricsSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary.GetMetricsSummaryUseCase
import com.proactivedevs.lessoner.domain.metrics.DateRange
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate

@RestController
class MetricsController(
    private val getMetricsSummaryUseCase: GetMetricsSummaryUseCase,
    private val mapper: MetricsRestMapper,
) : MetricsApi {
    override fun getMetricsSummary(
        from: LocalDate,
        to: LocalDate,
        compareFrom: LocalDate,
        compareTo: LocalDate,
        timeZone: String,
    ): ResponseEntity<MetricsSummaryDTO> {
        val query =
            GetMetricsSummaryQuery(
                period = dateRange(from, to, "to"),
                comparisonPeriod = dateRange(compareFrom, compareTo, "compareTo"),
                zone = regionZone(timeZone),
            )
        return ResponseEntity.ok(this.mapper.toDto(this.getMetricsSummaryUseCase.execute(query)))
    }

    private fun dateRange(
        from: LocalDate,
        to: LocalDate,
        endParameter: String,
    ): DateRange =
        if (to < from) {
            throw InvalidRequestParameterException(endParameter)
        } else {
            DateRange(from, to)
        }
}
