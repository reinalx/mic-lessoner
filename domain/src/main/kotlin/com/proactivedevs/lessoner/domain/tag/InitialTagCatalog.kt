package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant

object InitialTagCatalog {
    val entries: List<TagName> =
        listOf(
            "Gramática",
            "Tiempos verbales",
            "Preposiciones",
            "Artículos",
            "Orden de palabras",
            "Vocabulario",
            "Traducción literal",
            "False friends",
            "Collocations",
            "Phrasal verbs",
            "Pronunciación",
            "Ortografía",
        ).map(TagName::of)

    fun tagsFor(
        ownerId: OwnerId,
        now: Instant,
    ): List<Tag> = entries.map { Tag.create(ownerId, it, now) }
}
