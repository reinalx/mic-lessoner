package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "entry")
class EntryDb(
    @Id
    var id: UUID = UUID(0, 0),
    var ownerId: UUID = UUID(0, 0),
    @Column(length = 500)
    var originalText: String = "",
    @Column(length = 500)
    var correctedText: String = "",
    @Column(length = 2000)
    var explanation: String? = null,
    var occurredAt: Instant = Instant.EPOCH,
    var createdAt: Instant = Instant.EPOCH,
    var updatedAt: Instant = Instant.EPOCH,
    var idempotencyKey: UUID = UUID(0, 0),
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64)
    var requestFingerprint: String = "",
)
