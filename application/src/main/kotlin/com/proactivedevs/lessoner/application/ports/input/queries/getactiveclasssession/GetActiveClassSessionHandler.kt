package com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class GetActiveClassSessionHandler(
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
) : GetActiveClassSessionUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: GetActiveClassSessionQuery): ClassSession? =
        this.classSessionRepository.findActive(this.currentOwner.get())
}
