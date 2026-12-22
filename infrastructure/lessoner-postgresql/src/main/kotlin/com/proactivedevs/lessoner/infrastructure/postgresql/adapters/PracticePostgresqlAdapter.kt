package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QEntryDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QPracticeTestDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QReviewItemDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.PracticeMapper
import com.querydsl.core.types.dsl.BooleanExpression
import com.querydsl.core.types.dsl.CaseBuilder
import com.querydsl.core.types.dsl.NumberExpression
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.stereotype.Repository
import java.time.Instant
import java.time.ZoneId

@Repository
class PracticePostgresqlAdapter(
    private val queryFactory: JPAQueryFactory,
    private val mapper: PracticeMapper,
) : PracticeRepository {
    override fun countReviews(
        ownerId: OwnerId,
        endOfToday: Instant,
    ): ReviewCounts {
        val total = ENTRY.count()
        val new = countWhen(REVIEW_ITEM.entryId.isNull)
        val recall = countWhen(REVIEW_ITEM.dueAt.lt(endOfToday))
        val mastered = countWhen(REVIEW_ITEM.mastered.isTrue)
        val counts =
            this.queryFactory
                .select(total, new, recall, mastered)
                .from(ENTRY)
                .leftJoin(REVIEW_ITEM)
                .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
                .where(ENTRY.ownerId.eq(ownerId.value))
                .fetchOne()
        return ReviewCounts(
            total = counts?.get(total)?.toInt() ?: 0,
            new = counts?.get(new)?.toInt() ?: 0,
            recall = counts?.get(recall)?.toInt() ?: 0,
            mastered = counts?.get(mastered)?.toInt() ?: 0,
        )
    }

    override fun nextReview(
        ownerId: OwnerId,
        endOfToday: Instant,
        zone: ZoneId,
    ): NextReview? {
        val firstDueAt =
            this.queryFactory
                .select(REVIEW_ITEM.dueAt.min())
                .from(ENTRY)
                .join(REVIEW_ITEM)
                .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
                .where(ENTRY.ownerId.eq(ownerId.value), REVIEW_ITEM.dueAt.goe(endOfToday))
                .fetchOne() ?: return null
        val date = firstDueAt.atZone(zone).toLocalDate()
        val entries =
            this.queryFactory
                .select(ENTRY.count())
                .from(ENTRY)
                .join(REVIEW_ITEM)
                .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
                .where(
                    ENTRY.ownerId.eq(ownerId.value),
                    REVIEW_ITEM.dueAt.goe(date.atStartOfDay(zone).toInstant()),
                    REVIEW_ITEM.dueAt.lt(date.plusDays(1).atStartOfDay(zone).toInstant()),
                ).fetchOne() ?: 0L
        return NextReview(date, entries.toInt())
    }

    override fun findTestInProgress(ownerId: OwnerId): PracticeTestProgress? =
        this.queryFactory
            .selectFrom(PRACTICE_TEST)
            .where(PRACTICE_TEST.ownerId.eq(ownerId.value), PRACTICE_TEST.endedAt.isNull)
            .fetchOne()
            ?.let(this.mapper::toProgress)

    override fun lastAnsweredAt(ownerId: OwnerId): Instant? =
        this.queryFactory
            .select(PRACTICE_TEST.lastAnsweredAt.max())
            .from(PRACTICE_TEST)
            .where(PRACTICE_TEST.ownerId.eq(ownerId.value))
            .fetchOne()

    override fun firstEntryAt(ownerId: OwnerId): Instant? =
        this.queryFactory
            .select(ENTRY.createdAt.min())
            .from(ENTRY)
            .where(ENTRY.ownerId.eq(ownerId.value))
            .fetchOne()

    private fun countWhen(condition: BooleanExpression): NumberExpression<Long> =
        CaseBuilder()
            .`when`(condition)
            .then(1L)
            .otherwise(0L)
            .sumLong()

    private companion object {
        val ENTRY: QEntryDb = QEntryDb.entryDb
        val REVIEW_ITEM: QReviewItemDb = QReviewItemDb.reviewItemDb
        val PRACTICE_TEST: QPracticeTestDb = QPracticeTestDb.practiceTestDb
    }
}
