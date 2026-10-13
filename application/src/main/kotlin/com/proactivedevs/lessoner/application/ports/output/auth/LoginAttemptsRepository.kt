package com.proactivedevs.lessoner.application.ports.output.auth

import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.auth.Username

interface LoginAttemptsRepository {
    fun lockFor(username: Username): LoginAttempts

    fun save(attempts: LoginAttempts)
}
