package com.proactivedevs.lessoner.application.utils.searchs

data class SearchResult<T>(
    val items: List<T>,
    val totalElements: Long,
    val totalPages: Int,
    val page: Int,
    val size: Int,
)
