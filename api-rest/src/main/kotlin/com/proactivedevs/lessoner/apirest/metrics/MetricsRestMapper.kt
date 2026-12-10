package com.proactivedevs.lessoner.apirest.metrics

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EvolutionGranularityDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.MetricsEvolutionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.MetricsSummaryDTO
import com.proactivedevs.lessoner.domain.metrics.EvolutionGranularity
import com.proactivedevs.lessoner.domain.metrics.MetricsEvolution
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import org.mapstruct.Mapper

@Mapper(componentModel = "spring")
interface MetricsRestMapper {
    fun toDto(summary: MetricsSummary): MetricsSummaryDTO

    fun toDto(evolution: MetricsEvolution): MetricsEvolutionDTO

    fun toDomain(granularity: EvolutionGranularityDTO): EvolutionGranularity
}
