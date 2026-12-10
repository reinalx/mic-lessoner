package com.proactivedevs.lessoner.application.ports.input.queries.getmetricsevolution

import com.proactivedevs.lessoner.domain.metrics.MetricsEvolution

interface GetMetricsEvolutionUseCase {
    fun execute(query: GetMetricsEvolutionQuery): MetricsEvolution
}
