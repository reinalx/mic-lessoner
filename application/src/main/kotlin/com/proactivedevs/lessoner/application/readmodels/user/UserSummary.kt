package com.proactivedevs.lessoner.application.readmodels.user

import com.proactivedevs.lessoner.domain.auth.Username
import java.time.Instant

data class UserSummary(
    val username: Username,
    val active: Boolean,
    val createdAt: Instant,
)
