package com.proactivedevs.lessoner.domain.metrics

data class PeriodCounts(
    val errors: Int,
    val improvements: Int,
    val finishedClasses: Int,
    val finishedClassErrors: Int,
)
