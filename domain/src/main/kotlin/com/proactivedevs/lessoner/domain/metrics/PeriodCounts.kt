package com.proactivedevs.lessoner.domain.metrics

data class PeriodCounts(
    val errors: Int,
    val improvements: Int,
    val finishedClasses: Int,
    val finishedClassErrors: Int,
) {
    operator fun plus(other: PeriodCounts): PeriodCounts =
        PeriodCounts(
            errors = this.errors + other.errors,
            improvements = this.improvements + other.improvements,
            finishedClasses = this.finishedClasses + other.finishedClasses,
            finishedClassErrors = this.finishedClassErrors + other.finishedClassErrors,
        )
}
