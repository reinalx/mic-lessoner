package com.proactivedevs.lessoner.domain.tag

object TagRanking {
    fun byUsage(usages: List<TagUsage>): List<Tag> =
        usages
            .sortedWith(compareByDescending<TagUsage> { it.entries }.thenBy(Tag.BY_NAME) { it.tag })
            .map { it.tag }
}
