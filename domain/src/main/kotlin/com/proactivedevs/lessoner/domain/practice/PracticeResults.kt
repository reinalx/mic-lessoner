package com.proactivedevs.lessoner.domain.practice

data class PracticeResults(
    val completedTests: Int,
    val scorePercentage: Int,
    val tests: List<PracticeTestOverview>,
) {
    companion object {
        const val LAST_TESTS = 10
        private const val MIN_TESTS = 2

        /** [latestCompleted] holds the last completed reviews, most recent first. */
        fun of(
            completedTests: Int,
            latestCompleted: List<PracticeTestOverview>,
        ): PracticeResults? {
            if (completedTests < MIN_TESTS) return null
            return PracticeResults(
                completedTests = completedTests,
                scorePercentage =
                    scorePercentage(latestCompleted.sumOf { it.answered }, latestCompleted.sumOf { it.wrong }),
                tests = latestCompleted.reversed(),
            )
        }
    }
}
