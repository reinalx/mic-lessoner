package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.readmodels.practice.EntriesByLevel
import com.proactivedevs.lessoner.application.readmodels.practice.PastTestCounts
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.Grade
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeCandidate
import com.proactivedevs.lessoner.domain.practice.PracticeEntry
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestOverview
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.PracticeTestStatus
import com.proactivedevs.lessoner.domain.practice.QuestionState
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.practice.Struggling
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QEntryDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QPracticeQuestionDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QPracticeTestDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QReviewItemDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.EntryMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.PracticeMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.PracticeTestJpaRepository
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.ReviewItemJpaRepository
import com.querydsl.core.types.OrderSpecifier
import com.querydsl.core.types.dsl.BooleanExpression
import com.querydsl.core.types.dsl.CaseBuilder
import com.querydsl.core.types.dsl.Expressions
import com.querydsl.core.types.dsl.NumberExpression
import com.querydsl.jpa.JPAExpressions
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@Repository
class PracticePostgresqlAdapter(
    private val queryFactory: JPAQueryFactory,
    private val mapper: PracticeMapper,
    private val entryMapper: EntryMapper,
    private val testRepository: PracticeTestJpaRepository,
    private val reviewItemRepository: ReviewItemJpaRepository,
    private val jdbcTemplate: JdbcTemplate,
) : PracticeRepository {
    override fun lockOwner(ownerId: OwnerId) {
        this.jdbcTemplate.queryForObject(
            "select pg_advisory_xact_lock(hashtextextended(?, 0))::text",
            String::class.java,
            "practice:${ownerId.value}",
        )
    }

    override fun findDueCandidates(
        ownerId: OwnerId,
        endOfToday: Instant,
    ): List<PracticeCandidate> =
        this.queryFactory
            .select(ENTRY, REVIEW_ITEM)
            .from(ENTRY)
            .leftJoin(REVIEW_ITEM)
            .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
            .leftJoin(ENTRY.tagIds)
            .fetchJoin()
            .where(
                ENTRY.ownerId.eq(ownerId.value),
                REVIEW_ITEM.entryId.isNull.or(REVIEW_ITEM.dueAt.lt(endOfToday)),
            ).fetch()
            .distinctBy { it.get(ENTRY)?.id }
            .map { row ->
                PracticeCandidate(
                    this.entryMapper.toDomain(requireNotNull(row.get(ENTRY))),
                    row.get(REVIEW_ITEM)?.let(this.mapper::toReviewItem),
                )
            }

    override fun findDistractorSources(
        ownerId: OwnerId,
        tagIds: Set<TagId>,
    ): List<Entry> {
        if (tagIds.isEmpty()) return emptyList()
        val tagged = QEntryDb("tagged")
        val tagId = Expressions.comparablePath(UUID::class.java, "tagId")
        return this.queryFactory
            .selectFrom(ENTRY)
            .leftJoin(ENTRY.tagIds)
            .fetchJoin()
            .where(
                ENTRY.ownerId.eq(ownerId.value),
                ENTRY.id.`in`(
                    JPAExpressions
                        .select(tagged.id)
                        .from(tagged)
                        .join(tagged.tagIds, tagId)
                        .where(tagId.`in`(tagIds.map { it.value })),
                ),
            ).orderBy(ENTRY.createdAt.asc(), ENTRY.id.asc())
            .fetch()
            .distinctBy { it.id }
            .map(this.entryMapper::toDomain)
    }

    override fun findTest(
        ownerId: OwnerId,
        id: PracticeTestId,
    ): PracticeTest? = this.testRepository.findByIdAndOwnerId(id.value, ownerId.value)?.let(this.mapper::toPracticeTest)

    override fun findTestForUpdate(
        ownerId: OwnerId,
        id: PracticeTestId,
    ): PracticeTest? = this.testRepository.findForUpdate(id.value, ownerId.value)?.let(this.mapper::toPracticeTest)

    override fun findTestInProgressForUpdate(ownerId: OwnerId): PracticeTest? =
        this.testRepository.findInProgressForUpdate(ownerId.value)?.let(this.mapper::toPracticeTest)

    override fun saveTest(test: PracticeTest) {
        this.testRepository.save(this.mapper.toDb(test))
    }

    override fun deleteTest(id: PracticeTestId) {
        this.testRepository.deleteById(id.value)
    }

    override fun findReviewItem(
        ownerId: OwnerId,
        entryId: EntryId,
    ): ReviewItem? =
        this.reviewItemRepository
            .findByEntryIdAndOwnerId(entryId.value, ownerId.value)
            ?.let(this.mapper::toReviewItem)

    override fun saveReviewItem(item: ReviewItem) {
        this.reviewItemRepository.save(this.mapper.toDb(item))
    }

    override fun deleteReviewItem(
        ownerId: OwnerId,
        entryId: EntryId,
    ) {
        this.reviewItemRepository.deleteByEntryIdAndOwnerId(entryId.value, ownerId.value)
    }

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

    override fun countByLevel(ownerId: OwnerId): EntriesByLevel {
        val entries = ENTRY.count()
        val rows =
            this.queryFactory
                .select(REVIEW_ITEM.level, REVIEW_ITEM.mastered, entries)
                .from(ENTRY)
                .leftJoin(REVIEW_ITEM)
                .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
                .where(ENTRY.ownerId.eq(ownerId.value))
                .groupBy(REVIEW_ITEM.level, REVIEW_ITEM.mastered)
                .fetch()
        val (mastered, unmastered) = rows.partition { it.get(REVIEW_ITEM.mastered) == true }
        return EntriesByLevel(
            newEntries = unmastered.filter { it.get(REVIEW_ITEM.level) == null }.sumOf { it.get(entries)!!.toInt() },
            levels =
                unmastered
                    .mapNotNull { row ->
                        row.get(REVIEW_ITEM.level)?.let { ReviewLevel(it.toInt()) to row.get(entries)!!.toInt() }
                    }.toMap(),
            masteredEntries = mastered.sumOf { it.get(entries)!!.toInt() },
        )
    }

    override fun countPastTests(ownerId: OwnerId): PastTestCounts {
        val completed = countWhen(PRACTICE_TEST.outcome.eq(PracticeTestStatus.COMPLETED))
        val abandoned = countWhen(PRACTICE_TEST.outcome.eq(PracticeTestStatus.ABANDONED))
        val counts =
            this.queryFactory
                .select(completed, abandoned)
                .from(PRACTICE_TEST)
                .where(*isPast(ownerId))
                .fetchOne()
        return PastTestCounts(
            completed = counts?.get(completed)?.toInt() ?: 0,
            abandoned = counts?.get(abandoned)?.toInt() ?: 0,
        )
    }

    override fun findPastTests(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<PracticeTestOverview> =
        searchResult(
            items = overviews(isPast(ownerId), page.toLong() * size, size),
            total = countPastTests(ownerId).total.toLong(),
            page = page,
            size = size,
        )

    override fun findLastCompletedTests(
        ownerId: OwnerId,
        limit: Int,
    ): List<PracticeTestOverview> =
        overviews(isPast(ownerId) + PRACTICE_TEST.outcome.eq(PracticeTestStatus.COMPLETED), 0, limit)

    override fun countPastTestsEndedBetween(
        ownerId: OwnerId,
        from: Instant,
        to: Instant,
    ): Long =
        this.queryFactory
            .select(PRACTICE_TEST.count())
            .from(PRACTICE_TEST)
            .where(*isPast(ownerId), PRACTICE_TEST.endedAt.goe(from), PRACTICE_TEST.endedAt.lt(to))
            .fetchOne() ?: 0L

    override fun findStrugglingEntries(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<PracticeEntry> =
        practiceEntries(
            ownerId,
            REVIEW_ITEM.lapses
                .goe(Struggling.MIN_LAPSES)
                .and(REVIEW_ITEM.level.lt(Struggling.BELOW_LEVEL.toShort())),
            listOf(REVIEW_ITEM.lapses.desc(), REVIEW_ITEM.reviewedAt.desc()),
            page,
            size,
        )

    override fun findMasteredEntries(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<PracticeEntry> =
        practiceEntries(ownerId, REVIEW_ITEM.mastered.isTrue, listOf(REVIEW_ITEM.masteredAt.desc()), page, size)

    private fun isPast(ownerId: OwnerId): Array<BooleanExpression> =
        arrayOf(
            PRACTICE_TEST.ownerId.eq(ownerId.value),
            PRACTICE_TEST.endedAt.isNotNull,
            PRACTICE_TEST.answered.gt(0),
        )

    private fun overviews(
        conditions: Array<BooleanExpression>,
        offset: Long,
        limit: Int,
    ): List<PracticeTestOverview> {
        val questions = countWhen(QUESTION.state.ne(QuestionState.SKIPPED))
        val answered = countWhen(QUESTION.state.eq(QuestionState.ANSWERED))
        val wrong = countWhen(QUESTION.grade.eq(Grade.WRONG))
        val elapsed =
            CaseBuilder()
                .`when`(QUESTION.state.eq(QuestionState.ANSWERED))
                .then(QUESTION.elapsedMs)
                .otherwise(0)
                .sumLong()
        return this.queryFactory
            .select(PRACTICE_TEST.id, PRACTICE_TEST.outcome, PRACTICE_TEST.endedAt, questions, answered, wrong, elapsed)
            .from(PRACTICE_TEST)
            .join(PRACTICE_TEST.items, QUESTION)
            .where(*conditions)
            .groupBy(PRACTICE_TEST.id, PRACTICE_TEST.outcome, PRACTICE_TEST.endedAt)
            .orderBy(PRACTICE_TEST.endedAt.desc(), PRACTICE_TEST.id.desc())
            .offset(offset)
            .limit(limit.toLong())
            .fetch()
            .map {
                PracticeTestOverview(
                    id = PracticeTestId(it.get(PRACTICE_TEST.id)!!),
                    status = it.get(PRACTICE_TEST.outcome)!!,
                    finishedAt = it.get(PRACTICE_TEST.endedAt)!!,
                    questions = it.get(questions)!!.toInt(),
                    answered = it.get(answered)!!.toInt(),
                    wrong = it.get(wrong)!!.toInt(),
                    elapsed = Duration.ofMillis(it.get(elapsed)!!),
                )
            }
    }

    private fun practiceEntries(
        ownerId: OwnerId,
        condition: BooleanExpression,
        order: List<OrderSpecifier<*>>,
        page: Int,
        size: Int,
    ): SearchResult<PracticeEntry> {
        val rows =
            this.queryFactory
                .select(ENTRY.originalText, ENTRY.correctedText, REVIEW_ITEM)
                .from(ENTRY)
                .join(REVIEW_ITEM)
                .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
                .where(ENTRY.ownerId.eq(ownerId.value), condition)
                .orderBy(*order.toTypedArray(), REVIEW_ITEM.entryId.asc())
                .offset(page.toLong() * size)
                .limit(size.toLong())
                .fetch()
        val total =
            this.queryFactory
                .select(ENTRY.count())
                .from(ENTRY)
                .join(REVIEW_ITEM)
                .on(REVIEW_ITEM.entryId.eq(ENTRY.id))
                .where(ENTRY.ownerId.eq(ownerId.value), condition)
                .fetchOne() ?: 0L
        val items =
            rows.map {
                val item = this.mapper.toReviewItem(it.get(REVIEW_ITEM)!!)
                PracticeEntry.of(item.entryId, it.get(ENTRY.originalText)!!, it.get(ENTRY.correctedText)!!, item.memory)
            }
        return searchResult(items, total, page, size)
    }

    private fun <T> searchResult(
        items: List<T>,
        total: Long,
        page: Int,
        size: Int,
    ) = SearchResult(items, total, ((total + size - 1) / size).toInt(), page, size)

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
        val QUESTION: QPracticeQuestionDb = QPracticeQuestionDb.practiceQuestionDb
    }
}
