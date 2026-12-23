package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "review_item")
class ReviewItemDb(
    @Id
    var entryId: UUID = UUID(0, 0),
    var ownerId: UUID = UUID(0, 0),
    var level: Short = 1,
    var mastered: Boolean = false,
    var reviewedAt: Instant = Instant.EPOCH,
    var dueAt: Instant = Instant.EPOCH,
    var lapses: Int = 0,
    var writingFailureStreak: Short = 0,
    var recoveryHits: Short = 0,
    var hits: Int = 0,
    var masteredAt: Instant? = null,
)
