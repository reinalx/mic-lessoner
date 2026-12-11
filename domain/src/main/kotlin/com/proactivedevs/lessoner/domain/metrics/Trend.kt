package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

enum class Trend {
    BETTER,
    WORSE,
    SAME,
    ;

    companion object {
        private val TOLERANCE = BigDecimal("0.1")

        fun betweenAverages(
            current: BigDecimal,
            previous: BigDecimal,
        ): Trend {
            val difference = current - previous
            return if (difference.abs() < previous * TOLERANCE) SAME else whenFewerIsBetter(difference)
        }

        fun whenFewerIsBetter(difference: BigDecimal): Trend =
            when {
                difference.signum() < 0 -> BETTER
                difference.signum() > 0 -> WORSE
                else -> SAME
            }
    }
}
