package com.proactivedevs.lessoner.application.utils.searchs

interface SearchQuery<F> {
    val filters: F
    val page: Int
    val size: Int
}
