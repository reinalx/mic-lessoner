package com.proactivedevs.lessoner.application.ports.input.queries.getmetricsevolution

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.metrics.EvolutionPeriods
import com.proactivedevs.lessoner.domain.metrics.MetricsEvolution
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDate

@Service
class GetMetricsEvolutionHandler(
    private val metricsRepository: MetricsRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : GetMetricsEvolutionUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetMetricsEvolutionQuery): MetricsEvolution {
        val ownerId = this.currentOwner.get()
        val counted =
            EvolutionPeriods.endingAt(query.selection.to, query.granularity).map {
                it to this.metricsRepository.countBetween(ownerId, it.start(query.zone), it.end(query.zone))
            }
        return MetricsEvolution.of(
            granularity = query.granularity,
            counted = counted,
            selection = query.selection,
            today = LocalDate.now(this.clock.withZone(query.zone)),
            firstActivity =
                this.metricsRepository.firstActivityAt(ownerId)?.let { LocalDate.ofInstant(it, query.zone) },
        )
    }
}
