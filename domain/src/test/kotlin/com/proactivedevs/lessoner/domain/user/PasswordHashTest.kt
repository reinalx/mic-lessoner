package com.proactivedevs.lessoner.domain.user

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class PasswordHashTest {
    private val hash = "\$2a\$10\$" + "a".repeat(53)

    @Test
    fun givenBcryptHash_whenOf_thenKeepsIt() {
        assertThat(PasswordHash.of(this.hash).value).isEqualTo(this.hash)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "plain-text", "\$2a\$10\$tooShort"])
    fun givenSomethingElse_whenOfOrNull_thenReturnsNull(raw: String) {
        assertThat(PasswordHash.ofOrNull(raw)).isNull()
    }

    @Test
    fun givenHash_whenToString_thenDoesNotExposeIt() {
        assertThat(PasswordHash.of(this.hash).toString()).doesNotContain(this.hash)
    }
}
