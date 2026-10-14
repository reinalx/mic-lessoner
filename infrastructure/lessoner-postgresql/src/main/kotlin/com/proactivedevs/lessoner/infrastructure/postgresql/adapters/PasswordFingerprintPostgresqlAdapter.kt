package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.auth.PasswordFingerprintRepository
import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.PasswordFingerprintMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.PasswordFingerprintJpaRepository
import org.springframework.stereotype.Repository
import java.time.Clock

@Repository
class PasswordFingerprintPostgresqlAdapter(
    private val jpaRepository: PasswordFingerprintJpaRepository,
    private val mapper: PasswordFingerprintMapper,
    private val clock: Clock,
) : PasswordFingerprintRepository {
    override fun find(ownerId: OwnerId): PasswordFingerprint? =
        this.jpaRepository
            .findById(ownerId.value)
            .map(this.mapper::toDomain)
            .orElse(null)

    override fun save(
        ownerId: OwnerId,
        fingerprint: PasswordFingerprint,
    ) {
        this.jpaRepository.save(this.mapper.toDb(ownerId, fingerprint, this.clock.instant()))
    }
}
