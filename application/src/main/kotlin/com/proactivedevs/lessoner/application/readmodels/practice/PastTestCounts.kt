package com.proactivedevs.lessoner.application.readmodels.practice

data class PastTestCounts(
    val completed: Int,
    val abandoned: Int,
) {
    val total: Int get() = this.completed + this.abandoned
}
