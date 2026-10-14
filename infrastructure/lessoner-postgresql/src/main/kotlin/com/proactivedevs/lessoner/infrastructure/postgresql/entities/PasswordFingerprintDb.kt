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
@Table(name = "password_fingerprint")
class PasswordFingerprintDb(
    @Id
    var ownerId: UUID = UUID(0, 0),
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64)
    var fingerprint: String = "",
    var updatedAt: Instant = Instant.EPOCH,
)
