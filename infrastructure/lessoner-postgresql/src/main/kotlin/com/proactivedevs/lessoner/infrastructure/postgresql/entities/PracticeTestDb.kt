package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "practice_test")
class PracticeTestDb(
    @Id
    var id: UUID = UUID(0, 0),
    var ownerId: UUID = UUID(0, 0),
    var startedAt: Instant = Instant.EPOCH,
    var questions: Short = 1,
    var answered: Short = 0,
    var lastAnsweredAt: Instant? = null,
    var endedAt: Instant? = null,
)
