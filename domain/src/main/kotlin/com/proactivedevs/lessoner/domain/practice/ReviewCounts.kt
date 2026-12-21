package com.proactivedevs.lessoner.domain.practice

data class ReviewCounts(
    val total: Int,
    val new: Int,
    val recall: Int,
    val mastered: Int,
) {
    val due: Int get() = this.new + this.recall

    val isUpToDate: Boolean get() = this.total > 0 && this.due == 0
}
