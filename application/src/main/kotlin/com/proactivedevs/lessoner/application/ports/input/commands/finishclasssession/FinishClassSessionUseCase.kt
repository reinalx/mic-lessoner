package com.proactivedevs.lessoner.application.ports.input.commands.finishclasssession

import com.proactivedevs.lessoner.domain.classsession.ClassSession

interface FinishClassSessionUseCase {
    fun execute(command: FinishClassSessionCommand): ClassSession
}
