package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "app_user")
class UserDb(
    @Id
    var ownerId: UUID = UUID(0, 0),
    var username: String = "",
    var passwordHash: String = "",
    var active: Boolean = true,
    var createdAt: Instant = Instant.EPOCH,
    var updatedAt: Instant = Instant.EPOCH,
)
