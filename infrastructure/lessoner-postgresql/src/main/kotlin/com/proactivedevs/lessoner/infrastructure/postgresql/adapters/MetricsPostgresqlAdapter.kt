package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QClassSessionDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QEntryDb
import com.querydsl.core.types.dsl.BooleanExpression
import com.querydsl.core.types.dsl.CaseBuilder
import com.querydsl.core.types.dsl.NumberExpression
import com.querydsl.jpa.JPAExpressions
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class MetricsPostgresqlAdapter(
    private val queryFactory: JPAQueryFactory,
) : MetricsRepository {
    override fun countBetween(
        ownerId: OwnerId,
        start: Instant,
        end: Instant,
    ): PeriodCounts {
        val errors = countOf(EntryType.ERROR)
        val improvements = countOf(EntryType.IMPROVEMENT)
        val totals =
            this.queryFactory
                .select(errors, improvements)
                .from(ENTRY)
                .where(
                    ENTRY.ownerId.eq(ownerId.value),
                    ENTRY.occurredAt.goe(start),
                    ENTRY.occurredAt.lt(end),
                ).fetchOne()
        val finishedClasses = finishedStartedBetween(ownerId, start, end)
        return PeriodCounts(
            errors = totals?.get(errors)?.toInt() ?: 0,
            improvements = totals?.get(improvements)?.toInt() ?: 0,
            finishedClasses = countClasses(finishedClasses),
            finishedClassErrors = countErrorsOfClasses(ownerId, finishedClasses),
        )
    }

    override fun firstActivityAt(ownerId: OwnerId): Instant? {
        val firstEntry =
            this.queryFactory
                .select(ENTRY.occurredAt.min())
                .from(ENTRY)
                .where(ENTRY.ownerId.eq(ownerId.value))
                .fetchOne()
        val firstClass =
            this.queryFactory
                .select(CLASS_SESSION.startedAt.min())
                .from(CLASS_SESSION)
                .where(CLASS_SESSION.ownerId.eq(ownerId.value))
                .fetchOne()
        return listOfNotNull(firstEntry, firstClass).minOrNull()
    }

    private fun countOf(type: EntryType): NumberExpression<Long> =
        CaseBuilder()
            .`when`(ENTRY.type.eq(type))
            .then(1L)
            .otherwise(0L)
            .sumLong()

    private fun finishedStartedBetween(
        ownerId: OwnerId,
        start: Instant,
        end: Instant,
    ): BooleanExpression =
        CLASS_SESSION.ownerId
            .eq(ownerId.value)
            .and(CLASS_SESSION.endedAt.isNotNull)
            .and(CLASS_SESSION.startedAt.goe(start))
            .and(CLASS_SESSION.startedAt.lt(end))

    private fun countClasses(where: BooleanExpression): Int =
        this.queryFactory
            .select(CLASS_SESSION.count())
            .from(CLASS_SESSION)
            .where(where)
            .fetchOne()
            ?.toInt() ?: 0

    private fun countErrorsOfClasses(
        ownerId: OwnerId,
        classes: BooleanExpression,
    ): Int =
        this.queryFactory
            .select(ENTRY.count())
            .from(ENTRY)
            .where(
                ENTRY.ownerId.eq(ownerId.value),
                ENTRY.type.eq(EntryType.ERROR),
                ENTRY.classSessionId.`in`(JPAExpressions.select(CLASS_SESSION.id).from(CLASS_SESSION).where(classes)),
            ).fetchOne()
            ?.toInt() ?: 0

    private companion object {
        val ENTRY: QEntryDb = QEntryDb.entryDb
        val CLASS_SESSION: QClassSessionDb = QClassSessionDb.classSessionDb
    }
}
