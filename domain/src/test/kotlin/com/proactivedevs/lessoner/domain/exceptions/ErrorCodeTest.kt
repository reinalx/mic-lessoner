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

    @Test
    fun authErrorCodes_haveTheStatusOfTheContract() {
        assertThat(ErrorCode.INVALID_CREDENTIALS.status).isEqualTo(401)
        assertThat(ErrorCode.LOGIN_LOCKED.status).isEqualTo(429)
        assertThat(ErrorCode.UNAUTHENTICATED.status).isEqualTo(401)
        assertThat(ErrorCode.SESSION_EXPIRED.status).isEqualTo(401)
        assertThat(ErrorCode.ACCESS_DENIED.status).isEqualTo(403)
    }

    @Test
    fun idempotencyKeyReused_hasConflictStatus() {
        assertThat(ErrorCode.IDEMPOTENCY_KEY_REUSED.status).isEqualTo(409)
    }

    @Test
    fun entryNotFound_hasNotFoundStatusAndMessage() {
        assertThat(ErrorCode.ENTRY_NOT_FOUND.status).isEqualTo(404)
        assertThat(ErrorCode.ENTRY_NOT_FOUND.message).isEqualTo("Entry not found")
    }

    @Test
    fun tagNotFound_hasNotFoundStatusAndMessage() {
        assertThat(ErrorCode.TAG_NOT_FOUND.status).isEqualTo(404)
        assertThat(ErrorCode.TAG_NOT_FOUND.message).isEqualTo("Tag not found")
    }

    @Test
    fun classSessionAlreadyActive_hasConflictStatus() {
        assertThat(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE.status).isEqualTo(409)
    }

    @Test
    fun classSessionAlreadyFinished_hasConflictStatusAndMessage() {
        assertThat(ErrorCode.CLASS_SESSION_ALREADY_FINISHED.status).isEqualTo(409)
        assertThat(ErrorCode.CLASS_SESSION_ALREADY_FINISHED.message).isEqualTo("The class session is already finished")
    }

    @Test
    fun classSessionNotFound_hasNotFoundStatusAndMessage() {
        assertThat(ErrorCode.CLASS_SESSION_NOT_FOUND.status).isEqualTo(404)
        assertThat(ErrorCode.CLASS_SESSION_NOT_FOUND.message).isEqualTo("Class session not found")
    }

    @Test
    fun tagNameErrors_haveConflictStatus() {
        assertThat(ErrorCode.TAG_NAME_IN_USE.status).isEqualTo(409)
        assertThat(ErrorCode.TAG_NAME_DELETED.status).isEqualTo(409)
    }

    @Test
    fun userErrorCodes_haveTheirStatus() {
        assertThat(ErrorCode.USER_NOT_FOUND.status).isEqualTo(404)
        assertThat(ErrorCode.USERNAME_IN_USE.status).isEqualTo(409)
        assertThat(ErrorCode.INVALID_NEW_PASSWORD.status).isEqualTo(400)
    }
}
