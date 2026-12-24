package com.proactivedevs.lessoner.domain.user

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class NewPasswordTest {
    @ParameterizedTest
    @ValueSource(ints = [8, 72])
    fun givenAnAllowedLength_whenOf_thenKeepsThePassword(length: Int) {
        assertThat(NewPassword.of("a".repeat(length)).value).hasSize(length)
    }

    @Test
    fun givenMultiByteCharactersUpToTheByteLimit_whenOf_thenAcceptsThem() {
        assertThat(NewPassword.of("ñ".repeat(36)).value).hasSize(36)
    }

    @Test
    fun givenSevenCharacters_whenOf_thenFails() {
        assertInvalid("a".repeat(7))
    }

    @Test
    fun givenSeventyThreeBytes_whenOf_thenFails() {
        assertInvalid("ñ".repeat(36) + "a")
    }

    @Test
    fun givenPassword_whenToString_thenDoesNotExposeIt() {
        assertThat(NewPassword.of("secret-password").toString()).doesNotContain("secret-password")
    }

    private fun assertInvalid(raw: String) {
        assertThatThrownBy { NewPassword.of(raw) }
            .isInstanceOf(FunctionalException::class.java)
            .extracting("code")
            .isEqualTo(ErrorCode.INVALID_NEW_PASSWORD.code)
    }
}
