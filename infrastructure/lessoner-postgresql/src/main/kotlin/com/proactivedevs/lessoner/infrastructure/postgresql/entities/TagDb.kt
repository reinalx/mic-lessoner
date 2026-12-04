package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import com.proactivedevs.lessoner.domain.tag.TagColor
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "tag")
class TagDb(
    @Id
    var id: UUID = UUID(0, 0),
    var ownerId: UUID = UUID(0, 0),
    @Column(length = 40)
    var name: String = "",
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    var color: TagColor = TagColor.INDIGO,
    var createdAt: Instant = Instant.EPOCH,
    var deletedAt: Instant? = null,
)
