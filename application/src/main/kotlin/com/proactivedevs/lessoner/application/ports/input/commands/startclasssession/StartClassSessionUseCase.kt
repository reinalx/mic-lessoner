package com.proactivedevs.lessoner.application.ports.input.commands.startclasssession

import com.proactivedevs.lessoner.domain.classsession.ClassSession

interface StartClassSessionUseCase {
    fun execute(command: StartClassSessionCommand): ClassSession
}
