package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import com.proactivedevs.lessoner.domain.entry.EntryType
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.SQLRestriction
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "entry")
@SQLRestriction("deleted_at is null")
class EntryDb(
    @Id
    var id: UUID = UUID(0, 0),
    var ownerId: UUID = UUID(0, 0),
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    var type: EntryType = EntryType.ERROR,
    @Column(length = 500)
    var originalText: String = "",
    @Column(length = 500)
    var correctedText: String = "",
    @Column(length = 2000)
    var explanation: String? = null,
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "entry_tag", joinColumns = [JoinColumn(name = "entry_id")])
    @Column(name = "tag_id")
    var tagIds: MutableSet<UUID> = mutableSetOf(),
    var classSessionId: UUID? = null,
    var occurredAt: Instant = Instant.EPOCH,
    var createdAt: Instant = Instant.EPOCH,
    var updatedAt: Instant = Instant.EPOCH,
    var idempotencyKey: UUID = UUID(0, 0),
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64)
    var requestFingerprint: String = "",
    var deletedAt: Instant? = null,
)
