package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

data class MetricsChanges(
    val errorsPerClass: IndicatorChange?,
    val errorsPerImprovement: IndicatorChange?,
    val errors: IndicatorChange,
    val improvements: IndicatorChange,
    val classes: IndicatorChange,
) {
    companion object {
        fun between(
            current: PeriodMetrics,
            previous: PeriodMetrics,
            sameLength: Boolean,
        ): MetricsChanges =
            MetricsChanges(
                errorsPerClass = judgedIfKnown(current.errorsPerClass, previous.errorsPerClass),
                errorsPerImprovement = judgedIfKnown(current.errorsPerImprovement, previous.errorsPerImprovement),
                errors =
                    if (sameLength) {
                        IndicatorChange.judged(current.errors.toBigDecimal(), previous.errors.toBigDecimal())
                    } else {
                        IndicatorChange.unjudged(current.errors, previous.errors)
                    },
                improvements = IndicatorChange.unjudged(current.improvements, previous.improvements),
                classes = IndicatorChange.unjudged(current.classes, previous.classes),
            )

        private fun judgedIfKnown(
            current: BigDecimal?,
            previous: BigDecimal?,
        ): IndicatorChange? =
            if (current == null || previous == null) {
                null
            } else {
                IndicatorChange.judged(current, previous)
            }
    }
}
