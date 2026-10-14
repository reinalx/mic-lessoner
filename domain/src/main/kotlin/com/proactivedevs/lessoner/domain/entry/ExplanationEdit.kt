package com.proactivedevs.lessoner.domain.entry

sealed interface ExplanationEdit {
    data object Keep : ExplanationEdit

    data class Replace(
        val explanation: Explanation?,
    ) : ExplanationEdit
}
