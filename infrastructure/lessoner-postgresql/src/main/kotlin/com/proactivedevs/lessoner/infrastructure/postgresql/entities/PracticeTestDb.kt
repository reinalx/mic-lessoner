package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import com.proactivedevs.lessoner.domain.practice.PracticeTestStatus
import jakarta.persistence.CascadeType
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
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
    @Enumerated(EnumType.STRING)
    var outcome: PracticeTestStatus? = null,
    @OneToMany(cascade = [CascadeType.ALL], orphanRemoval = true)
    @JoinColumn(name = "test_id", nullable = false, updatable = false)
    @OrderBy("position")
    var items: MutableList<PracticeQuestionDb> = mutableListOf(),
)
