package com.proactivedevs.lessoner.domain.practice

enum class Outcome { CORRECT, CORRECT_WITH_HINT, WRONG, RETRY }

/** [memory] is the new state of the entry, only when this answer has just closed its question. */
data class AnswerOutcome(
    val test: PracticeTest,
    val questionId: PracticeQuestionId,
    val outcome: Outcome,
    val response: List<String>,
    val correction: Correction?,
    val memory: MemoryState? = null,
)
