package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "class_session")
class ClassSessionDb(
    @Id
    var id: UUID = UUID(0, 0),
    var ownerId: UUID = UUID(0, 0),
    var title: String? = null,
    var note: String? = null,
    var startedAt: Instant = Instant.EPOCH,
    var endedAt: Instant? = null,
)
