package com.proactivedevs.lessoner.application.ports.output.metrics

import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant

interface MetricsRepository {
    fun countBetween(
        ownerId: OwnerId,
        start: Instant,
        end: Instant,
    ): PeriodCounts

    fun firstActivityAt(ownerId: OwnerId): Instant?
}
