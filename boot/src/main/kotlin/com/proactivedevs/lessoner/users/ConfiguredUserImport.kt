package com.proactivedevs.lessoner.users

import com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser.ImportConfiguredUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser.ImportConfiguredUserUseCase
import com.proactivedevs.lessoner.auth.AuthProperties
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.stereotype.Component

@Component
class ConfiguredUserImport(
    private val importConfiguredUserUseCase: ImportConfiguredUserUseCase,
    private val properties: AuthProperties,
) : SmartInitializingSingleton {
    // Spring also runs this at start-up in command mode, and the command asks for it again.
    private val imported by lazy {
        this.importConfiguredUserUseCase.execute(
            ImportConfiguredUserCommand(
                this.properties.username,
                this.properties.passwordHash,
                this.properties.ownerId,
            ),
        )
    }

    override fun afterSingletonsInstantiated() = run()

    fun run() = this.imported
}
