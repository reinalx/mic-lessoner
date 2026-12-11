package com.proactivedevs.lessoner.domain.metrics

import com.proactivedevs.lessoner.domain.tag.Tag

data class TagErrors(
    val tag: Tag?,
    val errors: Int,
    val previousErrors: Int?,
    val trend: TagTrend?,
) {
    val rise: Int
        get() = this.previousErrors?.let { this.errors - it } ?: 0

    val improved: Boolean
        get() =
            this.previousErrors != null &&
                this.previousErrors >= MIN_PREVIOUS_FOR_IMPROVEMENT &&
                -this.rise * 100 > this.previousErrors * IMPROVEMENT_PERCENT

    companion object {
        private const val MIN_PREVIOUS_FOR_IMPROVEMENT = 3
        private const val IMPROVEMENT_PERCENT = 10

        fun of(
            tag: Tag?,
            errors: Int,
            previousErrors: Int?,
        ): TagErrors = TagErrors(tag, errors, previousErrors, previousErrors?.let { TagTrend.between(errors, it) })
    }
}
