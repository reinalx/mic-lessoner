package com.proactivedevs.lessoner.domain.entry

data class EntryEdit(
    val originalText: EntryText? = null,
    val correctedText: EntryText? = null,
    val explanation: ExplanationEdit = ExplanationEdit.Keep,
)
