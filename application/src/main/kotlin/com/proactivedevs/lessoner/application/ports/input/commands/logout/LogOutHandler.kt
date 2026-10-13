package com.proactivedevs.lessoner.application.ports.input.commands.logout

import com.proactivedevs.lessoner.application.ports.output.auth.AuthSession
import org.springframework.stereotype.Service

@Service
class LogOutHandler(
    private val authSession: AuthSession,
) : LogOutUseCase {
    override fun execute(command: LogOutCommand) {
        this.authSession.end()
    }
}
