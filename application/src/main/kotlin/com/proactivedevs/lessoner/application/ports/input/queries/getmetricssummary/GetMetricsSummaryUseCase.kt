package com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary

import com.proactivedevs.lessoner.domain.metrics.MetricsSummary

interface GetMetricsSummaryUseCase {
    fun execute(query: GetMetricsSummaryQuery): MetricsSummary
}
