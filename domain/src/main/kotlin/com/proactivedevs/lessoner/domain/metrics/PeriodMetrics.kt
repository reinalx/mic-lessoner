package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal
import java.math.RoundingMode

data class PeriodMetrics(
    val errors: Int,
    val improvements: Int,
    val classes: Int,
    val errorsPerClass: BigDecimal?,
    val errorsPerImprovement: BigDecimal?,
) {
    val hasData: Boolean
        get() = this.errors > 0 || this.improvements > 0 || this.classes > 0

    companion object {
        private const val DECIMALS = 1

        fun of(counts: PeriodCounts): PeriodMetrics =
            PeriodMetrics(
                errors = counts.errors,
                improvements = counts.improvements,
                classes = counts.finishedClasses,
                errorsPerClass = ratio(counts.finishedClassErrors, counts.finishedClasses),
                errorsPerImprovement = ratio(counts.errors, counts.improvements),
            )

        private fun ratio(
            dividend: Int,
            divisor: Int,
        ): BigDecimal? =
            if (divisor == 0) {
                null
            } else {
                dividend.toBigDecimal().divide(divisor.toBigDecimal(), DECIMALS, RoundingMode.HALF_UP)
            }
    }
}
