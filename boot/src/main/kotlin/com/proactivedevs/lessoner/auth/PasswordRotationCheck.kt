package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.input.commands.passwordrotation.ApplyPasswordRotationCommand
import com.proactivedevs.lessoner.application.ports.input.commands.passwordrotation.ApplyPasswordRotationUseCase
import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.stereotype.Component

@Component
class PasswordRotationCheck(
    private val applyPasswordRotationUseCase: ApplyPasswordRotationUseCase,
    private val properties: AuthProperties,
) : SmartInitializingSingleton {
    override fun afterSingletonsInstantiated() = run()

    fun run() {
        val command =
            ApplyPasswordRotationCommand(
                OwnerId(checkNotNull(this.properties.ownerId)),
                PasswordFingerprint.of(checkNotNull(this.properties.passwordHash)),
            )
        this.applyPasswordRotationUseCase.execute(command)
    }
}
