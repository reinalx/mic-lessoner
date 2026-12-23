package com.proactivedevs.lessoner.domain.practice

import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

data class PracticeTestOverview(
    val id: PracticeTestId,
    val status: PracticeTestStatus,
    val finishedAt: Instant,
    val questions: Int,
    val answered: Int,
    val wrong: Int,
    val elapsed: Duration,
) {
    val scorePercentage: Int get() = scorePercentage(this.answered, this.wrong)
}

fun scorePercentage(
    answered: Int,
    wrong: Int,
): Int = (100.0 * (answered - wrong) / answered).roundToInt()
