package com.proactivedevs.lessoner.domain.tag

object TagAssignment {
    fun missing(
        requested: Set<TagId>,
        found: List<Tag>,
        kept: Set<TagId> = emptySet(),
    ): Set<TagId> = requested - found.filter { !it.isDeleted || it.id in kept }.map { it.id }.toSet()
}
