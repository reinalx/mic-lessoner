package com.proactivedevs.lessoner.application.interceptor

import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {
    @ExceptionHandler(FunctionalException::class)
    fun handleFunctionalException(ex: FunctionalException): ResponseEntity<Map<String, Any>> {
        val errorResponse = generateErrorResponse(ex.code, ex.message ?: "").toMutableMap()
        ex.details?.let { errorResponse["details"] = it }
        return ResponseEntity.status(ex.status).body(errorResponse)
    }

    @ExceptionHandler(Exception::class)
    fun handleException(ex: Exception): ResponseEntity<Map<String, Any>> {
        log.error(ex.message, ex)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(generateErrorResponse("INTERNAL_SERVER_ERROR", "An unexpected error occurred."))
    }

    private fun generateErrorResponse(
        errorCode: String,
        errorMessage: String,
    ): Map<String, Any> =
        mapOf(
            "errorCode" to errorCode,
            "errorMessage" to errorMessage,
        )

    companion object {
        private val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)
    }
}
