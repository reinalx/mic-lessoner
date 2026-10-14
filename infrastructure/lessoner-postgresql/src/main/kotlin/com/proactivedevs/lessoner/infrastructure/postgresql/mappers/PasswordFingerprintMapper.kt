package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PasswordFingerprintDb
import org.mapstruct.Mapper
import java.time.Instant

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
abstract class PasswordFingerprintMapper {
    abstract fun toDb(
        ownerId: OwnerId,
        fingerprint: PasswordFingerprint,
        updatedAt: Instant,
    ): PasswordFingerprintDb

    fun toDomain(db: PasswordFingerprintDb): PasswordFingerprint = PasswordFingerprint.restore(db.fingerprint)
}
