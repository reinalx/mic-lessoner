package com.proactivedevs.lessoner.domain.practice

data class PracticeTestProgress(
    val id: PracticeTestId,
    val answered: Int,
    val questions: Int,
) {
    init {
        require(answered in 0..questions) { "The answered questions must be between 0 and the questions of the test" }
    }
}
