package com.proactivedevs.lessoner.application.ports.output.user

import com.proactivedevs.lessoner.domain.user.NewPassword
import com.proactivedevs.lessoner.domain.user.PasswordHash

interface PasswordHasher {
    fun hash(password: NewPassword): PasswordHash
}
