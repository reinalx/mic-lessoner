package com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser

data class ImportConfiguredUserCommand(
    val username: String?,
    val passwordHash: String?,
    val ownerId: String?,
) {
    override fun toString(): String = "ImportConfiguredUserCommand(username=$username)"
}
