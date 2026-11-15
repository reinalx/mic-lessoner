package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.ClassSessionMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.ClassSessionJpaRepository
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

@Repository
class ClassSessionPostgresqlAdapter(
    private val jpaRepository: ClassSessionJpaRepository,
    private val mapper: ClassSessionMapper,
    private val jdbcTemplate: JdbcTemplate,
) : ClassSessionRepository {
    override fun lockOwner(ownerId: OwnerId) {
        this.jdbcTemplate.queryForObject(
            "select pg_advisory_xact_lock(hashtextextended(?, 0))::text",
            String::class.java,
            ownerId.value.toString(),
        )
    }

    override fun findActive(ownerId: OwnerId): ClassSession? =
        this.jpaRepository.findByOwnerIdAndEndedAtIsNull(ownerId.value)?.let(this.mapper::toDomain)

    override fun findById(
        ownerId: OwnerId,
        id: ClassSessionId,
    ): ClassSession? = this.jpaRepository.findByIdAndOwnerId(id.value, ownerId.value)?.let(this.mapper::toDomain)

    override fun save(session: ClassSession) {
        this.jpaRepository.saveAndFlush(this.mapper.toDb(session))
    }
}
