package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QClassSessionDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.ClassSessionMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.ClassSessionJpaRepository
import com.querydsl.core.types.dsl.BooleanExpression
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class ClassSessionPostgresqlAdapter(
    private val jpaRepository: ClassSessionJpaRepository,
    private val mapper: ClassSessionMapper,
    private val jdbcTemplate: JdbcTemplate,
    private val queryFactory: JPAQueryFactory,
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

    override fun findFinished(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<ClassSession> {
        val where = finishedOf(ownerId)
        val totalElements = countWhere(where)
        val items =
            this.queryFactory
                .selectFrom(CLASS_SESSION)
                .where(where)
                .orderBy(CLASS_SESSION.startedAt.desc(), CLASS_SESSION.id.desc())
                .offset(page.toLong() * size)
                .limit(size.toLong())
                .fetch()
                .map(this.mapper::toDomain)
        return SearchResult(items, totalElements, Math.ceilDiv(totalElements, size.toLong()).toInt(), page, size)
    }

    override fun countFinishedStartedBetween(
        ownerId: OwnerId,
        from: Instant,
        to: Instant,
    ): Long = countWhere(finishedOf(ownerId).and(CLASS_SESSION.startedAt.goe(from)).and(CLASS_SESSION.startedAt.lt(to)))

    override fun countFinishedEndedAfter(
        ownerId: OwnerId,
        since: Instant,
    ): Long = countWhere(finishedOf(ownerId).and(CLASS_SESSION.endedAt.gt(since)))

    override fun save(session: ClassSession) {
        this.jpaRepository.saveAndFlush(this.mapper.toDb(session))
    }

    private fun finishedOf(ownerId: OwnerId): BooleanExpression =
        CLASS_SESSION.ownerId.eq(ownerId.value).and(CLASS_SESSION.endedAt.isNotNull)

    private fun countWhere(where: BooleanExpression): Long =
        this.queryFactory
            .select(CLASS_SESSION.count())
            .from(CLASS_SESSION)
            .where(where)
            .fetchOne() ?: 0L

    private companion object {
        val CLASS_SESSION: QClassSessionDb = QClassSessionDb.classSessionDb
    }
}
