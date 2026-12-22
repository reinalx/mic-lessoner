package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.entry.ClassSessionFilter
import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.entry.IdempotentEntry
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QClassSessionDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QEntryDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.QTagDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.EntryMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.EntryJpaRepository
import com.querydsl.core.types.ExpressionUtils
import com.querydsl.core.types.Predicate
import com.querydsl.core.types.dsl.BooleanExpression
import com.querydsl.core.types.dsl.Expressions
import com.querydsl.core.types.dsl.StringPath
import com.querydsl.jpa.JPAExpressions
import com.querydsl.jpa.impl.JPAQueryFactory
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

@Repository
class EntryPostgresqlAdapter(
    private val jpaRepository: EntryJpaRepository,
    private val mapper: EntryMapper,
    private val queryFactory: JPAQueryFactory,
) : EntryRepository {
    override fun insertIfAbsent(
        entry: Entry,
        key: IdempotencyKey,
        fingerprint: RequestFingerprint,
    ): Boolean {
        val db = this.mapper.toDb(entry, key, fingerprint)
        val inserted =
            this.jpaRepository.insertIfAbsent(
                db.id,
                db.ownerId,
                db.type.name,
                db.originalText,
                db.correctedText,
                db.explanation,
                db.classSessionId,
                db.occurredAt,
                db.createdAt,
                db.updatedAt,
                db.idempotencyKey,
                db.requestFingerprint,
            ) == 1
        if (inserted) db.tagIds.forEach { this.jpaRepository.insertTag(db.id, it) }
        return inserted
    }

    override fun findByIdempotencyKey(
        ownerId: OwnerId,
        key: IdempotencyKey,
    ): IdempotentEntry? =
        this.jpaRepository
            .findByOwnerIdAndIdempotencyKey(ownerId.value, key.value)
            ?.let(this.mapper::toIdempotentEntry)

    override fun findByClassSession(
        ownerId: OwnerId,
        classSessionId: ClassSessionId,
    ): List<Entry> =
        this.jpaRepository
            .findByOwnerIdAndClassSessionIdOrderByOccurredAtDescCreatedAtDesc(ownerId.value, classSessionId.value)
            .map(this.mapper::toDomain)

    override fun findByClassSessions(
        ownerId: OwnerId,
        classSessionIds: Collection<ClassSessionId>,
    ): List<Entry> =
        this.queryFactory
            .selectFrom(ENTRY)
            .distinct()
            .leftJoin(ENTRY.tagIds)
            .fetchJoin()
            .where(ENTRY.ownerId.eq(ownerId.value), ENTRY.classSessionId.`in`(classSessionIds.map { it.value }))
            .orderBy(ENTRY.occurredAt.desc(), ENTRY.createdAt.desc())
            .fetch()
            .map(this.mapper::toDomain)

    override fun findById(
        ownerId: OwnerId,
        id: EntryId,
    ): Entry? = this.jpaRepository.findByIdAndOwnerId(id.value, ownerId.value)?.let(this.mapper::toDomain)

    override fun findExistingIds(
        ownerId: OwnerId,
        ids: Collection<EntryId>,
    ): Set<EntryId> =
        this.queryFactory
            .select(ENTRY.id)
            .from(ENTRY)
            .where(ENTRY.ownerId.eq(ownerId.value), ENTRY.id.`in`(ids.map { it.value }))
            .fetch()
            .map(::EntryId)
            .toSet()

    override fun findPage(
        ownerId: OwnerId,
        filters: EntryFilters,
        page: Int,
        size: Int,
    ): SearchResult<Entry> {
        val where = listedBy(ownerId, filters)
        val totalElements = this.count(ownerId, filters)
        val ids =
            this.queryFactory
                .select(ENTRY.id)
                .from(ENTRY)
                .where(where)
                .orderBy(ENTRY.occurredAt.desc(), ENTRY.createdAt.desc(), ENTRY.id.desc())
                .offset(page.toLong() * size)
                .limit(size.toLong())
                .fetch()
        val items = if (ids.isEmpty()) emptyList() else fetchInOrder(ids)
        return SearchResult(items, totalElements, Math.ceilDiv(totalElements, size.toLong()).toInt(), page, size)
    }

    override fun count(
        ownerId: OwnerId,
        filters: EntryFilters,
    ): Long =
        this.queryFactory
            .select(ENTRY.count())
            .from(ENTRY)
            .where(listedBy(ownerId, filters))
            .fetchOne() ?: 0L

    override fun findForUpdate(
        ownerId: OwnerId,
        id: EntryId,
    ): Entry? = this.jpaRepository.findForUpdate(id.value, ownerId.value)?.let(this.mapper::toDomain)

    override fun update(entry: Entry) {
        val db = this.jpaRepository.getReferenceById(entry.id.value)
        this.mapper.updateDb(entry, db)
    }

    override fun markDeleted(
        ownerId: OwnerId,
        id: EntryId,
        now: Instant,
    ): Boolean = this.jpaRepository.markDeleted(id.value, ownerId.value, now) == 1

    override fun purgeDeletedExcept(
        ownerId: OwnerId,
        id: EntryId,
    ) {
        this.jpaRepository.purgeDeletedExcept(ownerId.value, id.value)
    }

    override fun restore(
        ownerId: OwnerId,
        id: EntryId,
    ): Boolean = this.jpaRepository.restore(id.value, ownerId.value) == 1

    private fun fetchInOrder(ids: List<UUID>): List<Entry> {
        val position = ids.withIndex().associate { it.value to it.index }
        return this.queryFactory
            .selectFrom(ENTRY)
            .distinct()
            .leftJoin(ENTRY.tagIds)
            .fetchJoin()
            .where(ENTRY.id.`in`(ids))
            .fetch()
            .sortedBy { position.getValue(it.id) }
            .map(this.mapper::toDomain)
    }

    private fun listedBy(
        ownerId: OwnerId,
        filters: EntryFilters,
    ): BooleanExpression =
        ENTRY.ownerId.eq(ownerId.value).and(
            ExpressionUtils.allOf(
                filters.pending?.let(::pendingCondition),
                filters.period?.let(::occurredIn),
                filters.type?.let { ENTRY.type.eq(it) },
                taggedAs(filters.tagIds, filters.untagged),
                filters.classSession?.let(::inClassSession),
                filters.search?.let { searchedBy(ownerId, it) },
            ),
        )

    private fun pendingCondition(pending: Boolean): BooleanExpression =
        if (pending) pendingOnly() else pendingOnly().not()

    private fun occurredIn(period: OccurrencePeriod): Predicate? =
        ExpressionUtils.allOf(
            period.start?.let { ENTRY.occurredAt.goe(it) },
            period.end?.let { ENTRY.occurredAt.lt(it) },
        )

    private fun taggedAs(
        tagIds: Set<TagId>,
        untagged: Boolean,
    ): Predicate? =
        ExpressionUtils.anyOf(
            tagIds.takeIf { it.isNotEmpty() }?.let(::taggedWithAny),
            ENTRY.tagIds.isEmpty.takeIf { untagged },
        )

    private fun taggedWithAny(tagIds: Set<TagId>): BooleanExpression {
        val tagId = Expressions.comparablePath(UUID::class.java, "tagId")
        return JPAExpressions
            .selectOne()
            .from(ENTRY.tagIds, tagId)
            .where(tagId.`in`(activeTagIds(tagIds)))
            .exists()
    }

    private fun activeTagIds(tagIds: Set<TagId>) =
        QTagDb.tagDb.let { tag ->
            JPAExpressions
                .select(tag.id)
                .from(tag)
                .where(tag.id.`in`(tagIds.map { it.value }), tag.deletedAt.isNull)
        }

    private fun inClassSession(filter: ClassSessionFilter): BooleanExpression =
        when (filter) {
            is ClassSessionFilter.Of -> ENTRY.classSessionId.eq(filter.classSessionId.value)
            ClassSessionFilter.None -> ENTRY.classSessionId.isNull
        }

    private fun searchedBy(
        ownerId: OwnerId,
        search: EntrySearch,
    ): Predicate? {
        val tagId = Expressions.comparablePath(UUID::class.java, "tagId")
        val matchingTagIds =
            JPAExpressions
                .select(TAG.id)
                .from(TAG)
                .where(TAG.ownerId.eq(ownerId.value), textMatches(TAG.name, search))
        val matchingClassSessionIds =
            JPAExpressions
                .select(CLASS_SESSION.id)
                .from(CLASS_SESSION)
                .where(CLASS_SESSION.ownerId.eq(ownerId.value), textMatches(CLASS_SESSION.title, search))
        return ExpressionUtils.anyOf(
            textMatches(ENTRY.originalText, search),
            textMatches(ENTRY.correctedText, search),
            textMatches(ENTRY.explanation, search),
            JPAExpressions
                .selectOne()
                .from(ENTRY.tagIds, tagId)
                .where(tagId.`in`(matchingTagIds))
                .exists(),
            ENTRY.classSessionId.`in`(matchingClassSessionIds),
        )
    }

    private fun textMatches(
        text: StringPath,
        search: EntrySearch,
    ): BooleanExpression =
        Expressions.booleanTemplate("function('lessoner_text_matches', {0}, {1}) = true", text, search.value)

    private fun pendingOnly(): BooleanExpression = ENTRY.explanation.isNull.or(ENTRY.tagIds.isEmpty)

    private companion object {
        val ENTRY: QEntryDb = QEntryDb.entryDb
        val TAG: QTagDb = QTagDb.tagDb
        val CLASS_SESSION: QClassSessionDb = QClassSessionDb.classSessionDb
    }
}
