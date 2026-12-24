package com.proactivedevs.lessoner.application.ports.input.commands.changepassword

data class ChangePasswordCommand(
    val username: String,
    val password: String,
) {
    override fun toString(): String = "ChangePasswordCommand(username=$username)"
}
