package com.proactivedevs.lessoner.domain.user

import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId

data class User(
    val ownerId: OwnerId,
    val username: Username,
    val passwordHash: PasswordHash,
    val active: Boolean = true,
) {
    fun changePassword(hash: PasswordHash): User = copy(passwordHash = hash)

    fun deactivate(): User = copy(active = false)

    fun reactivate(): User = copy(active = true)
}
