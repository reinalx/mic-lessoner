package com.proactivedevs.lessoner.application.ports.input.queries.geterrorsbytag

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.ErrorsByTag
import com.proactivedevs.lessoner.domain.metrics.PeriodMetrics
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.ZoneId

@Service
class GetErrorsByTagHandler(
    private val metricsRepository: MetricsRepository,
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
) : GetErrorsByTagUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetErrorsByTagQuery): ErrorsByTag {
        val ownerId = this.currentOwner.get()
        val metrics = metricsOf(ownerId, query.period, query.zone)
        val comparison = metricsOf(ownerId, query.comparisonPeriod, query.zone).takeIf { it.hasData }
        val current = errorsByTagOf(ownerId, query.period, query.zone)
        val previous = comparison?.let { errorsByTagOf(ownerId, query.comparisonPeriod, query.zone) }
        val tagIds = current.byTag.keys + previous?.byTag?.keys.orEmpty()
        return ErrorsByTag.of(
            period = query.period,
            comparisonPeriod = query.comparisonPeriod,
            errors = metrics.errors,
            previousErrors = comparison?.errors,
            current = current,
            previous = previous,
            tags = this.tagRepository.findAllByIds(ownerId, tagIds),
        )
    }

    private fun metricsOf(
        ownerId: OwnerId,
        range: DateRange,
        zone: ZoneId,
    ): PeriodMetrics =
        PeriodMetrics.of(this.metricsRepository.countBetween(ownerId, range.start(zone), range.end(zone)))

    private fun errorsByTagOf(
        ownerId: OwnerId,
        range: DateRange,
        zone: ZoneId,
    ): TagErrorCounts = this.metricsRepository.countErrorsByTag(ownerId, range.start(zone), range.end(zone))
}
