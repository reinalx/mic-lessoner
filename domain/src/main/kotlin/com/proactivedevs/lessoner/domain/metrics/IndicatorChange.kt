package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

data class IndicatorChange(
    val difference: BigDecimal,
    val trend: Trend?,
) {
    companion object {
        fun judged(
            current: BigDecimal,
            previous: BigDecimal,
        ): IndicatorChange {
            val difference = current - previous
            return IndicatorChange(difference, Trend.whenFewerIsBetter(difference))
        }

        fun unjudged(
            current: Int,
            previous: Int,
        ): IndicatorChange = IndicatorChange((current - previous).toBigDecimal(), null)
    }
}
