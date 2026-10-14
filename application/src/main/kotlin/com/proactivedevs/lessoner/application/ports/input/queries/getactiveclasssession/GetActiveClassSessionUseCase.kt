package com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession

import com.proactivedevs.lessoner.domain.classsession.ClassSession

interface GetActiveClassSessionUseCase {
    fun execute(query: GetActiveClassSessionQuery): ClassSession?
}
