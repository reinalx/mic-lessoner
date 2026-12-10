package com.proactivedevs.lessoner.apirest.metrics

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.MetricsSummaryDTO
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import org.mapstruct.Mapper

@Mapper(componentModel = "spring")
interface MetricsRestMapper {
    fun toDto(summary: MetricsSummary): MetricsSummaryDTO
}
