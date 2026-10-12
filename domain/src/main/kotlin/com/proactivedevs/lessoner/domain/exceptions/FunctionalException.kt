package com.proactivedevs.lessoner.domain.exceptions

class FunctionalException : RuntimeException {
    val code: String

    val status: Int

    val details: Map<String, Any>?

    constructor(code: String, status: Int, message: String) : super(message) {
        this.code = code
        this.status = status
        this.details = null
    }

    constructor(code: String, status: Int, message: String, cause: Throwable) : super(message, cause) {
        this.code = code
        this.status = status
        this.details = null
    }

    constructor(error: ErrorCode) : this(error.code, error.status, error.message)

    constructor(error: ErrorCode, cause: Throwable) : this(error.code, error.status, error.message, cause)

    constructor(error: ErrorCode, details: Map<String, Any>) : super(error.message) {
        this.code = error.code
        this.status = error.status
        this.details = details
    }

    companion object {
        private const val serialVersionUID: Long = 5773333409155145909L
    }
}
