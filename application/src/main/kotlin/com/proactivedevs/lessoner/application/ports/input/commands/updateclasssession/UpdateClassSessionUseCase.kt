package com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession

import com.proactivedevs.lessoner.domain.classsession.ClassSession

interface UpdateClassSessionUseCase {
    fun execute(command: UpdateClassSessionCommand): ClassSession
}
