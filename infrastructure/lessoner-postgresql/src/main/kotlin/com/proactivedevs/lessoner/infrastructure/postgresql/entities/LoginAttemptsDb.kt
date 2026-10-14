package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "login_attempt")
class LoginAttemptsDb(
    @Id
    var username: String = "",
    var failedAttempts: Int = 0,
    var lockedUntil: Instant? = null,
    var updatedAt: Instant = Instant.EPOCH,
)
