package com.proactivedevs.lessoner.domain.practice.exercise

import com.proactivedevs.lessoner.domain.practice.MemoryState

enum class GapMode {
    CHOICE,
    WRITE,
    ;

    companion object {
        private const val WRITING_LEVEL = 3
        private const val WRITING_LEVEL_IN_TOP_TAGS = 2

        fun of(
            memory: MemoryState?,
            inTopErrorTags: Boolean,
        ): GapMode {
            if (memory == null || memory.isRecovering) return CHOICE
            val writingFrom = if (inTopErrorTags) WRITING_LEVEL_IN_TOP_TAGS else WRITING_LEVEL
            return if (memory.mastered || memory.level.value >= writingFrom) WRITE else CHOICE
        }
    }
}

data class Gap(
    val answer: String,
    val said: String,
    val options: List<String>,
)

sealed interface Exercise {
    data class ChooseCorrect(
        val sentences: List<String>,
        val correctIndex: Int,
    ) : Exercise

    data class FillGap(
        val parts: List<String>,
        val gaps: List<Gap>,
        val mode: GapMode,
    ) : Exercise
}
