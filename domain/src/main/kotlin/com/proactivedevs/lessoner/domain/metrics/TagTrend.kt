package com.proactivedevs.lessoner.domain.metrics

import kotlin.math.abs

enum class TagTrend {
    UP,
    DOWN,
    SAME,
    NEW,
    ;

    companion object {
        private const val STABLE_PERCENT = 10

        fun between(
            errors: Int,
            previousErrors: Int,
        ): TagTrend =
            when {
                previousErrors == 0 -> NEW
                abs(errors - previousErrors) * 100 < previousErrors * STABLE_PERCENT -> SAME
                errors > previousErrors -> UP
                else -> DOWN
            }
    }
}
