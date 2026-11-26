package com.proactivedevs.lessoner.domain.entry.search

data class TextRange(
    val start: Int,
    val end: Int,
) {
    init {
        require(start in 0 until end) { "A text range needs 0 <= start < end" }
    }
}
