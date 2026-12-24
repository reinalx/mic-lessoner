package com.proactivedevs.lessoner.application.ports.input.queries.listusers

import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.application.readmodels.user.UserSummary
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListUsersHandler(
    private val userRepository: UserRepository,
) : ListUsersUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListUsersQuery): List<UserSummary> = this.userRepository.findAll()
}
