package com.proactivedevs.lessoner.domain.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant

object InitialTagCatalog {
    val entries: List<Pair<TagName, TagColor>> =
        listOf(
            "Gramática" to TagColor.INDIGO,
            "Tiempos verbales" to TagColor.GREEN,
            "Preposiciones" to TagColor.ORANGE,
            "Artículos" to TagColor.LIME,
            "Orden de palabras" to TagColor.YELLOW,
            "Vocabulario" to TagColor.PINK,
            "Traducción literal" to TagColor.SKY,
            "False friends" to TagColor.PURPLE,
            "Collocations" to TagColor.CYAN,
            "Phrasal verbs" to TagColor.RED,
            "Pronunciación" to TagColor.TEAL,
            "Ortografía" to TagColor.SLATE,
        ).map { (name, color) -> TagName.of(name) to color }

    fun tagsFor(
        ownerId: OwnerId,
        now: Instant,
    ): List<Tag> = entries.map { (name, color) -> Tag.create(ownerId, name, color, now) }
}
