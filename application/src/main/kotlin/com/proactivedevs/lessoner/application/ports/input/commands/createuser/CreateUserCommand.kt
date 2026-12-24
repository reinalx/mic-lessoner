package com.proactivedevs.lessoner.application.ports.input.commands.createuser

data class CreateUserCommand(
    val username: String,
    val password: String,
) {
    override fun toString(): String = "CreateUserCommand(username=$username)"
}
