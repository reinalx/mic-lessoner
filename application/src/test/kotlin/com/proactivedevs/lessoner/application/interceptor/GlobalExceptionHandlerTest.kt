package com.proactivedevs.lessoner.application.interceptor

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class GlobalExceptionHandlerTest {
    private val globalExceptionHandler = GlobalExceptionHandler()

    @Test
    fun handleFunctionalException_shouldReturnErrorResponseWithErrorCodeStatus() {
        // Given
        val exception = FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)

        // When
        val response = globalExceptionHandler.handleFunctionalException(exception)

        // Then
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
        assertThat(response.body).isNotNull
        assertThat(response.body!!["errorCode"]).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
        assertThat(response.body!!["errorMessage"]).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.message)
    }

    @Test
    fun handleFunctionalException_shouldIncludeDetailsWhenPresent() {
        // Given
        val details = mapOf<String, Any>("resourceId" to 42)
        val exception = FunctionalException(ErrorCode.RESOURCE_NOT_FOUND, details)

        // When
        val response = globalExceptionHandler.handleFunctionalException(exception)

        // Then
        assertThat(response.statusCode).isEqualTo(HttpStatus.NOT_FOUND)
        assertThat(response.body!!["details"]).isEqualTo(details)
    }

    @Test
    fun handleException_shouldReturnInternalServerErrorResponse() {
        // Given
        val exception = RuntimeException("boom")

        // When
        val response = globalExceptionHandler.handleException(exception)

        // Then
        assertThat(response.statusCode).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)
        assertThat(response.body!!["errorCode"]).isEqualTo("INTERNAL_SERVER_ERROR")
        assertThat(response.body!!["errorMessage"]).isEqualTo("An unexpected error occurred.")
    }
}
