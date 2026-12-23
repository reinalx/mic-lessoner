package com.proactivedevs.lessoner.domain.practice

import java.time.Duration

data class ReviewLevel(
    val value: Int,
) {
    init {
        require(value in FIRST_VALUE..LAST_VALUE) { "A review level must be between $FIRST_VALUE and $LAST_VALUE" }
    }

    val interval: Duration get() = Duration.ofDays(INTERVAL_DAYS[this.value - FIRST_VALUE])

    fun next(): ReviewLevel = ReviewLevel(minOf(this.value + 1, LAST_VALUE))

    companion object {
        private const val FIRST_VALUE = 1
        private const val LAST_VALUE = 5
        private val INTERVAL_DAYS = longArrayOf(1, 3, 7, 14, 30)

        val FIRST = ReviewLevel(FIRST_VALUE)
        val LAST = ReviewLevel(LAST_VALUE)
        val ALL = (FIRST_VALUE..LAST_VALUE).map(::ReviewLevel)
    }
}
