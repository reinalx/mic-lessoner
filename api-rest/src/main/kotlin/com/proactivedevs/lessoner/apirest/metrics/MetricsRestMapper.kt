package com.proactivedevs.lessoner.apirest.metrics

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.ErrorsByTagDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EvolutionGranularityDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.MetricsEvolutionDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.MetricsSummaryDTO
import com.proactivedevs.lessoner.domain.metrics.ErrorsByTag
import com.proactivedevs.lessoner.domain.metrics.EvolutionGranularity
import com.proactivedevs.lessoner.domain.metrics.MetricsEvolution
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import org.mapstruct.Mapper
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class MetricsRestMapper {
    abstract fun toDto(summary: MetricsSummary): MetricsSummaryDTO

    abstract fun toDto(evolution: MetricsEvolution): MetricsEvolutionDTO

    abstract fun toDto(errorsByTag: ErrorsByTag): ErrorsByTagDTO

    abstract fun toDomain(granularity: EvolutionGranularityDTO): EvolutionGranularity

    fun toValue(id: TagId): UUID = id.value

    fun toValue(name: TagName): String = name.value
}
