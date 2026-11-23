package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.tag.TagId

data class EntryEdit(
    val originalText: EntryText? = null,
    val correctedText: EntryText? = null,
    val explanation: ExplanationEdit = ExplanationEdit.Keep,
    val tagIds: Set<TagId>? = null,
    val classSession: ClassSessionChange = ClassSessionChange.Keep,
    val type: EntryType? = null,
)
