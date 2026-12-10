package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

enum class Trend {
    BETTER,
    WORSE,
    SAME,
    ;

    companion object {
        fun whenFewerIsBetter(difference: BigDecimal): Trend =
            when {
                difference.signum() < 0 -> BETTER
                difference.signum() > 0 -> WORSE
                else -> SAME
            }
    }
}
