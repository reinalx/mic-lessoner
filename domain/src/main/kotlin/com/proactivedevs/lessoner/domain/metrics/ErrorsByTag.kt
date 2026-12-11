package com.proactivedevs.lessoner.domain.metrics

import com.proactivedevs.lessoner.domain.tag.Tag

data class ErrorsByTag(
    val period: DateRange,
    val comparisonPeriod: DateRange,
    val errors: Int,
    val previousErrors: Int?,
    val tags: List<TagErrors>,
) {
    val mostErrors: List<TagErrors>
        get() = this.tags.filter { it.tag != null && it.errors > 0 }.take(HIGHLIGHTS)

    val mostImproved: List<TagErrors>
        get() =
            this.tags
                .filter { it.tag != null && it.improved }
                .sortedWith(LARGEST_FALL_FIRST)
                .take(HIGHLIGHTS)

    companion object {
        private const val HIGHLIGHTS = 3

        private val BY_TAG_NAME: Comparator<TagErrors> = compareBy(nullsLast(Tag.BY_NAME)) { it.tag }
        private val RANKING: Comparator<TagErrors> =
            compareByDescending<TagErrors> { it.errors }.thenByDescending { it.rise }.then(BY_TAG_NAME)
        private val LARGEST_FALL_FIRST: Comparator<TagErrors> = compareBy<TagErrors> { it.rise }.then(BY_TAG_NAME)

        fun of(
            period: DateRange,
            comparisonPeriod: DateRange,
            errors: Int,
            previousErrors: Int?,
            current: TagErrorCounts,
            previous: TagErrorCounts?,
            tags: List<Tag>,
        ): ErrorsByTag {
            val tagged =
                tags.filterNot(Tag::isDeleted).map { tag ->
                    TagErrors.of(tag, current.byTag[tag.id] ?: 0, previous?.let { it.byTag[tag.id] ?: 0 })
                }
            val ranking =
                (tagged + TagErrors.of(null, current.untagged, previous?.untagged))
                    .filter { it.errors > 0 || (it.previousErrors ?: 0) > 0 }
                    .sortedWith(RANKING)
            return ErrorsByTag(period, comparisonPeriod, errors, previousErrors, ranking)
        }
    }
}
