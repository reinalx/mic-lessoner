package com.proactivedevs.lessoner.application.ports.output.user

import com.proactivedevs.lessoner.application.readmodels.user.UserSummary
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.user.User

interface UserRepository {
    fun find(username: Username): User?

    fun findAll(): List<UserSummary>

    /** Fails with `USERNAME_IN_USE` when the username or the owner is already taken. */
    fun add(user: User)

    fun save(user: User)

    fun isEmpty(): Boolean
}
