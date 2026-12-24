package com.proactivedevs.lessoner.users

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PasswordPromptTest {
    @Test
    fun givenNoTerminal_whenAsk_thenReadsOneLine() {
        val lines = mutableListOf("secret-password", "other").iterator()

        assertThat(PasswordPrompt(null, lines::next).ask()).isEqualTo("secret-password")
    }

    @Test
    fun givenNoTerminalAndNoInput_whenAsk_thenReturnsEmpty() {
        assertThat(PasswordPrompt(null) { null }.ask()).isEmpty()
    }

    @Test
    fun givenTerminalAndTheSamePasswordTwice_whenAsk_thenReturnsIt() {
        assertThat(PasswordPrompt({ "secret-password" }) { null }.ask()).isEqualTo("secret-password")
    }

    @Test
    fun givenTerminalAndDifferentPasswords_whenAsk_thenReturnsNull() {
        val typed = mutableListOf("secret-password", "secret-passwore").iterator()

        assertThat(PasswordPrompt({ typed.next() }) { null }.ask()).isNull()
    }
}
