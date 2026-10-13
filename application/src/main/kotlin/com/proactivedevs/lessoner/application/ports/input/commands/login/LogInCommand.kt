package com.proactivedevs.lessoner.application.ports.input.commands.login

data class LogInCommand(
    val username: String,
    val password: String,
) {
    override fun toString(): String = "LogInCommand(username=$username)"
}
