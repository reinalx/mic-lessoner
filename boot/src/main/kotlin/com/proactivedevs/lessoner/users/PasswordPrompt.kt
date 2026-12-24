package com.proactivedevs.lessoner.users

import java.io.IOException

/** Asks twice without echo on a terminal; otherwise reads one line of the standard input. */
class PasswordPrompt(
    private val readHidden: ((String) -> String?)?,
    private val readLine: () -> String?,
) {
    /** Returns null when the two passwords typed on a terminal differ. */
    fun ask(): String? {
        val hidden = this.readHidden ?: return this.readLine.invoke().orEmpty()
        val password = hidden("Contraseña: ").orEmpty()
        return password.takeIf { it == hidden("Repite la contraseña: ").orEmpty() }
    }

    companion object {
        fun system(): PasswordPrompt {
            val standardInput = System.`in`.bufferedReader()
            val console = System.console()
            val hiddenInput: ((String) -> String?)? =
                when {
                    console != null -> { prompt -> console.readPassword(prompt)?.concatToString() }
                    stty("echo") -> { prompt -> readWithoutEcho(prompt, standardInput::readLine) }
                    else -> null
                }
            return PasswordPrompt(hiddenInput, standardInput::readLine)
        }

        // Java offers no console when the output is redirected, although the input may still be a terminal.
        private fun readWithoutEcho(
            prompt: String,
            answer: () -> String?,
        ): String? {
            val restoreEcho = Thread { stty("echo") }
            Runtime.getRuntime().addShutdownHook(restoreEcho)
            stty("-echo")
            try {
                System.err.print(prompt)
                return answer()
            } finally {
                stty("echo")
                System.err.println()
                Runtime.getRuntime().removeShutdownHook(restoreEcho)
            }
        }

        private fun stty(mode: String): Boolean =
            try {
                ProcessBuilder("stty", mode)
                    .redirectInput(ProcessBuilder.Redirect.INHERIT)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                    .waitFor() == 0
            } catch (_: IOException) {
                false
            }
    }
}
