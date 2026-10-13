package com.proactivedevs.lessoner.domain.exceptions

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class ErrorCodeTest {
    @ParameterizedTest
    @EnumSource(ErrorCode::class)
    fun code_returnsEnumName_forEveryErrorCode(errorCode: ErrorCode) {
        assertThat(errorCode.code).isEqualTo(errorCode.name)
    }

    @Test
    fun resourceNotFound_hasNotFoundStatusAndMessage() {
        assertThat(ErrorCode.RESOURCE_NOT_FOUND.status).isEqualTo(404)
        assertThat(ErrorCode.RESOURCE_NOT_FOUND.message).isEqualTo("Resource not found")
    }
}
