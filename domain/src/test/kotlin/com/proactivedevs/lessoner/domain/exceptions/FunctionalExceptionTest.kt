package com.proactivedevs.lessoner.domain.exceptions

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FunctionalExceptionTest {
    @Test
    fun givenRawParams_whenConstructWithCodeStatusMessage_thenFieldsMatch() {
        // Given
        val code = "MY_CODE"
        val status = 400
        val message = "something went wrong"

        // When
        val exception = FunctionalException(code, status, message)

        // Then
        assertThat(exception.code).isEqualTo(code)
        assertThat(exception.status).isEqualTo(status)
        assertThat(exception.message).isEqualTo(message)
        assertThat(exception.details).isNull()
        assertThat(exception.cause).isNull()
    }

    @Test
    fun givenRawParamsAndCause_whenConstructWithCodeStatusMessageAndCause_thenFieldsMatch() {
        // Given
        val code = "MY_CODE"
        val status = 500
        val message = "something went wrong"
        val cause = RuntimeException("root cause")

        // When
        val exception = FunctionalException(code, status, message, cause)

        // Then
        assertThat(exception.code).isEqualTo(code)
        assertThat(exception.status).isEqualTo(status)
        assertThat(exception.message).isEqualTo(message)
        assertThat(exception.cause).isEqualTo(cause)
    }

    @Test
    fun givenErrorCode_whenConstructWithErrorCode_thenFieldsMatchErrorCode() {
        // When
        val exception = FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)

        // Then
        assertThat(exception.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
        assertThat(exception.status).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.status)
        assertThat(exception.message).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.message)
        assertThat(exception.details).isNull()
    }

    @Test
    fun givenErrorCodeAndCause_whenConstructWithErrorCodeAndCause_thenFieldsMatch() {
        // Given
        val cause = RuntimeException("root cause")

        // When
        val exception = FunctionalException(ErrorCode.RESOURCE_NOT_FOUND, cause)

        // Then
        assertThat(exception.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
        assertThat(exception.status).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.status)
        assertThat(exception.message).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.message)
        assertThat(exception.cause).isEqualTo(cause)
    }

    @Test
    fun givenErrorCodeAndDetails_whenConstructWithErrorCodeAndDetails_thenFieldsMatch() {
        // Given
        val details = mapOf<String, Any>("resourceId" to 42)

        // When
        val exception = FunctionalException(ErrorCode.RESOURCE_NOT_FOUND, details)

        // Then
        assertThat(exception.code).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.code)
        assertThat(exception.status).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.status)
        assertThat(exception.message).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND.message)
        assertThat(exception.details).isEqualTo(details)
    }
}
