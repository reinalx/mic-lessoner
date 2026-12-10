package com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.MetricsSummary
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.ZoneId

@Service
class GetMetricsSummaryHandler(
    private val metricsRepository: MetricsRepository,
    private val currentOwner: CurrentOwner,
) : GetMetricsSummaryUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetMetricsSummaryQuery): MetricsSummary {
        val ownerId = this.currentOwner.get()
        return MetricsSummary.of(
            query.period,
            query.comparisonPeriod,
            countsOf(ownerId, query.period, query.zone),
            countsOf(ownerId, query.comparisonPeriod, query.zone),
        )
    }

    private fun countsOf(
        ownerId: OwnerId,
        range: DateRange,
        zone: ZoneId,
    ): PeriodCounts = this.metricsRepository.countBetween(ownerId, range.start(zone), range.end(zone))
}
