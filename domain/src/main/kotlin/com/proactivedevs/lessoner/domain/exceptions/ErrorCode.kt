package com.proactivedevs.lessoner.domain.exceptions

enum class ErrorCode(
    val status: Int,
    val message: String,
) {
    RESOURCE_NOT_FOUND(404, "Resource not found"),
    ;

    val code: String get() = name
}
