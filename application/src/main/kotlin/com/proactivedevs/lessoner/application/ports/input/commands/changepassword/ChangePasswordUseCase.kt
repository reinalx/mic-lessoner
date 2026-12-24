package com.proactivedevs.lessoner.application.ports.input.commands.changepassword

interface ChangePasswordUseCase {
    fun execute(command: ChangePasswordCommand)
}
