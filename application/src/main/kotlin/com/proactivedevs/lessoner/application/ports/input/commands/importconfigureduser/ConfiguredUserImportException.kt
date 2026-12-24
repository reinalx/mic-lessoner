package com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser

enum class ConfiguredUserVariable(
    val environmentName: String,
) {
    USERNAME("LESSONER_AUTH_USERNAME"),
    PASSWORD_HASH("LESSONER_AUTH_PASSWORD_HASH"),
    OWNER_ID("LESSONER_AUTH_OWNER_ID"),
}

sealed class ConfiguredUserImportException(
    message: String,
) : RuntimeException(message) {
    class InvalidConfiguration(
        val variables: List<ConfiguredUserVariable>,
    ) : ConfiguredUserImportException("Missing or invalid: ${variables.joinToString { it.environmentName }}")

    class OrphanedRecords :
        ConfiguredUserImportException(
            "There are records but no users. Set ${ConfiguredUserVariable.entries.joinToString {
                it.environmentName
            }} " +
                "once to keep access to them",
        )
}
