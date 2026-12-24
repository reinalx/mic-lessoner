package com.proactivedevs.lessoner.application.ports.input.queries.listusers

import com.proactivedevs.lessoner.application.readmodels.user.UserSummary

interface ListUsersUseCase {
    fun execute(query: ListUsersQuery): List<UserSummary>
}
