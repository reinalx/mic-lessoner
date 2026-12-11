package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.ClassSessionFilter
import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.entry.ClassSessionChange
import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryEdit
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.ExplanationEdit
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import jakarta.persistence.EntityManagerFactory
import org.assertj.core.api.Assertions.assertThat
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.logging.LogLevel
import org.springframework.boot.logging.LoggingSystem
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@IntegrationTest
class EntryRepositoryIT {
    @Autowired
    private lateinit var repository: EntryRepository

    @Autowired
    private lateinit var classSessionRepository: ClassSessionRepository

    @Autowired
    private lateinit var tagRepository: TagRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val ownerId = OwnerId(UUID.randomUUID())
    private val key = IdempotencyKey(UUID.randomUUID())

    private fun newTag(name: String) =
        Tag
            .create(
                this.ownerId,
                TagName.of("$name ${UUID.randomUUID()}".take(TagName.MAX_LENGTH)),
                Instant.now(),
            ).also { this.transactionTemplate.executeWithoutResult { _ -> this.tagRepository.saveAll(listOf(it)) } }

    private fun newEntry(
        owner: OwnerId = this.ownerId,
        explanation: Explanation? = null,
        tags: Set<Tag> = emptySet(),
        classSession: ClassSession? = null,
        occurredAt: String = "2026-10-14T10:15:30.123456Z",
        type: EntryType = EntryType.ERROR,
    ) = Entry.register(
        owner,
        EntryText.of("I have 30 years"),
        EntryText.of("I am 30 years old"),
        explanation,
        tags.map { it.id }.toSet(),
        classSession,
        Instant.parse(occurredAt),
        type = type,
    )

    private fun newSession(
        owner: OwnerId = this.ownerId,
        endedAt: Instant? = null,
    ) = ClassSession(ClassSessionId.new(), owner, null, null, Instant.parse("2026-10-14T09:00:00Z"), endedAt)
        .also { this.transactionTemplate.executeWithoutResult { _ -> this.classSessionRepository.save(it) } }

    private fun newFinishedSession(): ClassSession =
        newSession().also {
            this.transactionTemplate.executeWithoutResult { _ ->
                this.classSessionRepository.save(it.finish(it.startedAt.plusSeconds(3600)))
            }
        }

    private fun fingerprintOf(entry: Entry) =
        Entry.fingerprintOf(
            entry.originalText,
            entry.correctedText,
            entry.explanation,
            entry.tagIds,
            ClassSessionRequest.Unspecified,
            entry.type,
        )

    private fun insert(
        entry: Entry,
        key: IdempotencyKey = this.key,
    ) = checkNotNull(
        this.transactionTemplate.execute {
            this.repository.insertIfAbsent(
                entry,
                key,
                fingerprintOf(entry),
            )
        },
    )

    @Test
    fun givenNewKey_whenInsertIfAbsent_thenInsertsAndFindsItWithExactDatesAndFingerprint() {
        // Given
        val entry = newEntry(explanation = Explanation.of("Age goes with to be"))

        // When
        val inserted = insert(entry)

        // Then
        assertThat(inserted).isTrue()
        val found = this.repository.findByIdempotencyKey(this.ownerId, this.key)
        assertThat(found?.entry).isEqualTo(entry)
        assertThat(found?.fingerprint).isEqualTo(fingerprintOf(entry))
    }

    @Test
    fun givenImprovement_whenInsertIfAbsent_thenItIsStoredAndReadAsImprovement() {
        // Given
        val entry = newEntry(type = EntryType.IMPROVEMENT)

        // When
        insert(entry)

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.type,
        ).isEqualTo(EntryType.IMPROVEMENT)
    }

    @Test
    fun givenTypeEdit_whenUpdate_thenTheNewTypeIsStored() {
        // Given
        val entry = newEntry()
        insert(entry)
        val edited = entry.edit(EntryEdit(type = EntryType.IMPROVEMENT), Instant.parse("2026-10-15T08:00:00Z"))

        // When
        this.transactionTemplate.executeWithoutResult { _ -> this.repository.update(edited) }

        // Then
        val found = this.transactionTemplate.execute { this.repository.findForUpdate(this.ownerId, entry.id) }
        assertThat(found).isEqualTo(edited)
        assertThat(found?.type).isEqualTo(EntryType.IMPROVEMENT)
    }

    @Test
    fun givenUsedKey_whenInsertIfAbsent_thenDoesNotInsertAndKeepsTheFirst() {
        // Given
        val first = newEntry()
        insert(first)

        // When
        val inserted = insert(newEntry())

        // Then
        assertThat(inserted).isFalse()
        assertThat(this.repository.findByIdempotencyKey(this.ownerId, this.key)?.entry).isEqualTo(first)
    }

    @Test
    fun givenKeyOfOtherOwner_whenInsertIfAbsent_thenInserts() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        insert(newEntry(owner = other))

        // When
        val inserted = insert(newEntry())

        // Then
        assertThat(inserted).isTrue()
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.ownerId,
        ).isEqualTo(this.ownerId)
    }

    @Test
    fun givenUnknownKey_whenFindByIdempotencyKey_thenNull() {
        assertThat(this.repository.findByIdempotencyKey(this.ownerId, IdempotencyKey(UUID.randomUUID()))).isNull()
    }

    @Test
    fun givenOwnEntry_whenFindForUpdate_thenReturnsIt() {
        // Given
        val entry = newEntry()
        insert(entry)

        // When
        val found = this.transactionTemplate.execute { this.repository.findForUpdate(this.ownerId, entry.id) }

        // Then
        assertThat(found).isEqualTo(entry)
    }

    @Test
    fun givenEntryOfOtherOwner_whenFindForUpdate_thenNull() {
        // Given
        val entry = newEntry(owner = OwnerId(UUID.randomUUID()))
        insert(entry)

        // When
        val found = this.transactionTemplate.execute { this.repository.findForUpdate(this.ownerId, entry.id) }

        // Then
        assertThat(found).isNull()
    }

    @Test
    fun givenOwnEntryWithTagsAndSession_whenFindById_thenReturnsIt() {
        // Given
        val session = newSession()
        val entry = newEntry(tags = setOf(newTag("Grammar")), classSession = session)
        insert(entry)

        // When
        val found = this.transactionTemplate.execute { this.repository.findById(this.ownerId, entry.id) }

        // Then
        assertThat(found).isEqualTo(entry)
        assertThat(found?.classSessionId).isEqualTo(session.id)
    }

    @Test
    fun givenEntryOfOtherOwner_whenFindById_thenNull() {
        // Given
        val entry = newEntry(owner = OwnerId(UUID.randomUUID()))
        insert(entry)

        // When
        val found = this.transactionTemplate.execute { this.repository.findById(this.ownerId, entry.id) }

        // Then
        assertThat(found).isNull()
    }

    @Test
    fun givenUnknownId_whenFindById_thenNull() {
        assertThat(this.repository.findById(this.ownerId, EntryId(UUID.randomUUID()))).isNull()
    }

    @Test
    fun givenEdit_whenUpdate_thenOnlyEditableFieldsChange() {
        // Given
        val entry = newEntry()
        insert(entry)
        val edited =
            entry.edit(
                EntryEdit(
                    originalText = EntryText.of("I has 30 years"),
                    correctedText = EntryText.of("I am thirty"),
                    explanation = ExplanationEdit.Replace(Explanation.of("Age goes with to be")),
                ),
                Instant.parse("2026-10-15T08:00:00.5Z"),
            )

        // When
        this.transactionTemplate.executeWithoutResult { this.repository.update(edited) }

        // Then
        val found = this.repository.findByIdempotencyKey(this.ownerId, this.key)
        assertThat(found?.entry).isEqualTo(edited)
        assertThat(found?.entry?.occurredAt).isEqualTo(entry.occurredAt)
        assertThat(found?.entry?.createdAt).isEqualTo(entry.createdAt)
        assertThat(found?.fingerprint).isEqualTo(fingerprintOf(entry))
    }

    @Test
    fun givenTags_whenInsertIfAbsent_thenStoresThemAndReadsThemBack() {
        // Given
        val entry = newEntry(tags = setOf(newTag("Gramática"), newTag("Vocabulario")))

        // When
        insert(entry)

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.tagIds,
        ).isEqualTo(entry.tagIds)
    }

    @Test
    fun givenUsedKey_whenInsertIfAbsentWithOtherTags_thenKeepsTheFirstTags() {
        // Given
        val first = newEntry(tags = setOf(newTag("Gramática")))
        insert(first)

        // When
        insert(newEntry(tags = setOf(newTag("Vocabulario"))))

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.tagIds,
        ).isEqualTo(first.tagIds)
    }

    @Test
    fun givenTagsEdit_whenUpdate_thenReplacesTheSetAndKeepsTheRest() {
        // Given
        val kept = newTag("Gramática")
        val removed = newTag("Vocabulario")
        val added = newTag("Ortografía")
        val entry = newEntry(explanation = Explanation.of("x"), tags = setOf(kept, removed))
        insert(entry)
        val edited = entry.edit(EntryEdit(tagIds = setOf(kept.id, added.id)), Instant.parse("2026-10-15T08:00:00.5Z"))

        // When
        this.transactionTemplate.executeWithoutResult { this.repository.update(edited) }

        // Then
        val found = this.repository.findByIdempotencyKey(this.ownerId, this.key)?.entry
        assertThat(found?.tagIds).containsExactlyInAnyOrder(kept.id, added.id)
        assertThat(found).isEqualTo(edited)
    }

    @Test
    fun givenEmptyTags_whenUpdate_thenRemovesAllOfThem() {
        // Given
        val entry = newEntry(tags = setOf(newTag("Gramática")))
        insert(entry)

        // When
        this.transactionTemplate.executeWithoutResult {
            this.repository.update(entry.edit(EntryEdit(tagIds = emptySet()), Instant.parse("2026-10-15T08:00:00Z")))
        }

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.tagIds,
        ).isEmpty()
    }

    @Test
    fun givenEntryInASession_whenInsertIfAbsent_thenReadsTheSessionBack() {
        // Given
        val session = newSession()
        val entry = newEntry(classSession = session)

        // When
        insert(entry)

        // Then
        val found = this.repository.findByIdempotencyKey(this.ownerId, this.key)?.entry
        assertThat(found?.classSessionId).isEqualTo(session.id)
        assertThat(found).isEqualTo(entry)
    }

    @Test
    fun givenEntryWithoutSession_whenInsertIfAbsent_thenReadsNullBack() {
        // When
        insert(newEntry())

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.classSessionId,
        ).isNull()
    }

    @Test
    fun givenEntriesOfSeveralSessionsAndOwners_whenFindByClassSession_thenOnlyThoseOfThatSessionMostRecentFirst() {
        // Given
        val session = newSession()
        val oldest = newEntry(classSession = session, occurredAt = "2026-10-14T10:00:00Z")
        val newest = newEntry(classSession = session, occurredAt = "2026-10-14T10:40:00Z")
        val middle = newEntry(classSession = session, occurredAt = "2026-10-14T10:20:00Z")
        val withoutSession = newEntry()
        listOf(oldest, newest, middle, withoutSession).forEach { insert(it, IdempotencyKey(UUID.randomUUID())) }
        this.transactionTemplate.executeWithoutResult {
            this.classSessionRepository.save(session.finish(Instant.parse("2026-10-14T11:00:00Z")))
        }
        insert(newEntry(classSession = newSession()), IdempotencyKey(UUID.randomUUID()))

        // When
        val found = this.repository.findByClassSession(this.ownerId, session.id)

        // Then
        assertThat(found).containsExactly(newest, middle, oldest)
    }

    @Test
    fun givenSessionOfAnotherOwner_whenFindByClassSession_thenEmpty() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        val session = newSession(other)
        insert(newEntry(owner = other, classSession = session))

        // When / Then
        assertThat(this.repository.findByClassSession(this.ownerId, session.id)).isEmpty()
    }

    @Test
    fun givenSessionThatDoesNotExist_whenInsertIfAbsent_thenForeignKeyRejectsIt() {
        // Given
        val missing =
            ClassSession(ClassSessionId.new(), this.ownerId, null, null, Instant.parse("2026-10-14T09:00:00Z"))

        // When / Then
        assertThrows<DataIntegrityViolationException> { insert(newEntry(classSession = missing)) }
    }

    @Test
    fun givenEntriesOfSeveralSessions_whenFindByClassSessions_thenOnlyThoseOfTheGivenOnesWithTheirTags() {
        // Given
        val first = newFinishedSession()
        val second = newFinishedSession()
        val other = newFinishedSession()
        val grammar = newTag("Grammar")
        val vocabulary = newTag("Vocabulary")
        val withTags =
            newEntry(classSession = first, tags = setOf(grammar, vocabulary), explanation = Explanation.of("x"))
        val withoutTags = newEntry(classSession = second)
        val ofOther = newEntry(classSession = other)
        listOf(withTags, withoutTags, ofOther, newEntry()).forEach { insert(it, IdempotencyKey(UUID.randomUUID())) }

        // When
        val found = this.repository.findByClassSessions(this.ownerId, listOf(first.id, second.id))

        // Then
        assertThat(found).containsExactlyInAnyOrder(withTags, withoutTags)
        assertThat(found.first { it.id == withTags.id }.tagIds).containsExactlyInAnyOrder(grammar.id, vocabulary.id)
    }

    @Test
    fun givenSessionOfAnotherOwner_whenFindByClassSessions_thenEmpty() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        val session = newSession(other)
        insert(newEntry(owner = other, classSession = session))

        // When / Then
        assertThat(this.repository.findByClassSessions(this.ownerId, listOf(session.id))).isEmpty()
    }

    @Test
    fun givenManyTaggedEntries_whenFindByClassSessions_thenReadsThemWithASingleStatement() {
        // Given
        val session = newSession()
        val tags = setOf(newTag("Grammar"), newTag("Vocabulary"))
        repeat(5) {
            insert(
                newEntry(classSession = session, tags = tags, explanation = Explanation.of("x")),
                IdempotencyKey(UUID.randomUUID()),
            )
        }
        val statistics = this.entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.isStatisticsEnabled = true
        statistics.clear()

        // When
        val found = this.repository.findByClassSessions(this.ownerId, listOf(session.id))

        // Then
        assertThat(found).hasSize(5)
        assertThat(statistics.prepareStatementCount).isEqualTo(1)
        statistics.isStatisticsEnabled = false
    }

    @Test
    fun givenEntryInASession_whenUpdateMovesItToAnotherSession_thenOnlyTheSessionAndUpdatedAtChange() {
        // Given
        val entry = newEntry(classSession = newSession(endedAt = Instant.parse("2026-10-14T10:00:00Z")))
        insert(entry)
        val target = newSession()
        val moved =
            entry.edit(
                EntryEdit(classSession = ClassSessionChange.MoveTo(target.id)),
                Instant.parse("2026-10-15T08:00:00Z"),
            )

        // When
        this.transactionTemplate.executeWithoutResult { this.repository.update(moved) }

        // Then
        val found = this.repository.findByIdempotencyKey(this.ownerId, this.key)
        assertThat(found?.entry).isEqualTo(moved)
        assertThat(found?.entry?.classSessionId).isEqualTo(target.id)
        assertThat(found?.entry?.occurredAt).isEqualTo(entry.occurredAt)
        assertThat(found?.entry?.createdAt).isEqualTo(entry.createdAt)
        assertThat(found?.fingerprint).isEqualTo(fingerprintOf(entry))
        assertThat(this.repository.findByClassSession(this.ownerId, target.id)).containsExactly(moved)
    }

    @Test
    fun givenEntryInASession_whenUpdateRemovesItsSession_thenReadsNullBack() {
        // Given
        val session = newSession()
        val entry = newEntry(classSession = session)
        insert(entry)
        val removed =
            entry.edit(EntryEdit(classSession = ClassSessionChange.MoveTo(null)), Instant.parse("2026-10-15T08:00:00Z"))

        // When
        this.transactionTemplate.executeWithoutResult { this.repository.update(removed) }

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.classSessionId,
        ).isNull()
        assertThat(this.repository.findByClassSession(this.ownerId, session.id)).isEmpty()
    }

    @Test
    fun givenEntryWithoutSession_whenUpdateAssignsOne_thenReadsItBack() {
        // Given
        val entry = newEntry()
        insert(entry)
        val session = newSession()
        val assigned =
            entry.edit(
                EntryEdit(classSession = ClassSessionChange.MoveTo(session.id)),
                Instant.parse("2026-10-15T08:00:00Z"),
            )

        // When
        this.transactionTemplate.executeWithoutResult { this.repository.update(assigned) }

        // Then
        assertThat(
            this.repository
                .findByIdempotencyKey(this.ownerId, this.key)
                ?.entry
                ?.classSessionId,
        ).isEqualTo(session.id)
    }

    private val deletedAt = Instant.parse("2026-11-21T10:00:00Z")

    private fun markDeleted(
        entry: Entry,
        owner: OwnerId = this.ownerId,
        now: Instant = this.deletedAt,
    ) = checkNotNull(this.transactionTemplate.execute { this.repository.markDeleted(owner, entry.id, now) })

    private fun restore(
        entry: Entry,
        owner: OwnerId = this.ownerId,
    ) = checkNotNull(this.transactionTemplate.execute { this.repository.restore(owner, entry.id) })

    private fun purgeDeletedExcept(
        entry: Entry,
        owner: OwnerId = this.ownerId,
    ) = this.transactionTemplate.executeWithoutResult { this.repository.purgeDeletedExcept(owner, entry.id) }

    private fun deletedAtOf(entry: Entry): Instant? =
        this.jdbcTemplate
            .queryForList("SELECT deleted_at FROM lessoner.entry WHERE id = ?", entry.id.value)
            .single()["deleted_at"]
            ?.let { (it as Timestamp).toInstant() }

    private fun rowsOf(entry: Entry): Int =
        checkNotNull(
            this.jdbcTemplate.queryForObject(
                "SELECT count(*) FROM lessoner.entry WHERE id = ?",
                Int::class.java,
                entry.id.value,
            ),
        )

    private fun tagRowsOf(entry: Entry): Int =
        checkNotNull(
            this.jdbcTemplate.queryForObject(
                "SELECT count(*) FROM lessoner.entry_tag WHERE entry_id = ?",
                Int::class.java,
                entry.id.value,
            ),
        )

    private fun findForUpdate(entry: Entry) =
        this.transactionTemplate.execute { this.repository.findForUpdate(this.ownerId, entry.id) }

    @Test
    fun givenOwnEntry_whenMarkDeleted_thenTrueAndStoresTheDate() {
        // Given
        val entry = newEntry()
        insert(entry)

        // When
        val marked = markDeleted(entry)

        // Then
        assertThat(marked).isTrue()
        assertThat(deletedAtOf(entry)).isEqualTo(this.deletedAt)
    }

    @Test
    fun givenDeletedEntry_whenMarkDeletedAgain_thenTrueAndKeepsTheFirstDate() {
        // Given
        val entry = newEntry()
        insert(entry)
        markDeleted(entry)

        // When
        val marked = markDeleted(entry, now = this.deletedAt.plusSeconds(5))

        // Then
        assertThat(marked).isTrue()
        assertThat(deletedAtOf(entry)).isEqualTo(this.deletedAt)
    }

    @Test
    fun givenEntryOfOtherOwnerOrMissing_whenMarkDeleted_thenFalseAndUntouched() {
        // Given
        val entry = newEntry(owner = OwnerId(UUID.randomUUID()))
        insert(entry)

        // When / Then
        assertThat(markDeleted(entry)).isFalse()
        assertThat(markDeleted(newEntry())).isFalse()
        assertThat(deletedAtOf(entry)).isNull()
    }

    @Test
    fun givenDeletedEntries_whenPurgeDeletedExcept_thenRemovesOnlyTheOthersOfTheOwnerWithTheirTags() {
        // Given
        val tag = newTag("Gramática")
        val older = newEntry(tags = setOf(tag))
        val last = newEntry(tags = setOf(tag))
        val alive = newEntry(tags = setOf(tag))
        val otherOwner = OwnerId(UUID.randomUUID())
        val stranger = newEntry(owner = otherOwner)
        insert(older)
        insert(last, IdempotencyKey(UUID.randomUUID()))
        insert(alive, IdempotencyKey(UUID.randomUUID()))
        insert(stranger, IdempotencyKey(UUID.randomUUID()))
        markDeleted(older)
        markDeleted(last)
        markDeleted(stranger, owner = otherOwner)

        // When
        purgeDeletedExcept(last)

        // Then
        assertThat(rowsOf(older)).isZero()
        assertThat(tagRowsOf(older)).isZero()
        assertThat(rowsOf(last)).isOne()
        assertThat(tagRowsOf(last)).isOne()
        assertThat(rowsOf(alive)).isOne()
        assertThat(rowsOf(stranger)).isOne()
    }

    @Test
    fun givenDeletedEntry_whenRestore_thenTrueAndReadsItBackIntact() {
        // Given
        val session = newSession()
        val tag = newTag("Gramática")
        val entry =
            newEntry(explanation = Explanation.of("Age goes with to be"), tags = setOf(tag), classSession = session)
        insert(entry)
        markDeleted(entry)

        // When
        val restored = restore(entry)

        // Then
        assertThat(restored).isTrue()
        assertThat(deletedAtOf(entry)).isNull()
        assertThat(findForUpdate(entry)).isEqualTo(entry)
    }

    @Test
    fun givenEntryNotDeleted_whenRestore_thenTrueAndUnchanged() {
        // Given
        val entry = newEntry()
        insert(entry)

        // When / Then
        assertThat(restore(entry)).isTrue()
        assertThat(findForUpdate(entry)).isEqualTo(entry)
    }

    @Test
    fun givenDeletedEntryOfOtherOwnerOrPurged_whenRestore_thenFalse() {
        // Given
        val otherOwner = OwnerId(UUID.randomUUID())
        val stranger = newEntry(owner = otherOwner)
        insert(stranger)
        markDeleted(stranger, owner = otherOwner)

        // When / Then
        assertThat(restore(stranger)).isFalse()
        assertThat(deletedAtOf(stranger)).isNotNull()
        assertThat(restore(newEntry())).isFalse()
    }

    @Test
    fun givenDeletedEntry_whenFindByIdempotencyKey_thenStillFindsIt() {
        // Given
        val entry = newEntry()
        insert(entry)
        markDeleted(entry)

        // When
        val found = this.repository.findByIdempotencyKey(this.ownerId, this.key)

        // Then
        assertThat(found?.entry).isEqualTo(entry)
    }

    @Test
    fun givenDeletedEntry_whenReadByClassSessionOrForUpdate_thenItIsNotThere() {
        // Given
        val session = newSession()
        val kept = newEntry(classSession = session)
        val deleted = newEntry(classSession = session)
        insert(kept)
        insert(deleted, IdempotencyKey(UUID.randomUUID()))
        markDeleted(deleted)

        // When / Then
        assertThat(this.repository.findByClassSession(this.ownerId, session.id)).containsExactly(kept)
        assertThat(this.repository.findByClassSessions(this.ownerId, listOf(session.id))).containsExactly(kept)
        assertThat(findForUpdate(deleted)).isNull()
    }

    @Test
    fun givenEntriesWithTiedDates_whenFindPage_thenOrdersByOccurredAtAndThenIdDescending() {
        // Given
        val oldest = newEntry(occurredAt = "2026-10-03T09:00:00Z")
        val tiedA = newEntry(occurredAt = "2026-10-14T10:00:00Z")
        val tiedB = newEntry(occurredAt = "2026-10-14T10:00:00Z")
        val latest = newEntry(occurredAt = "2026-10-15T10:00:00Z")
        listOf(oldest, tiedA, tiedB, latest).forEach { insert(it, IdempotencyKey(UUID.randomUUID())) }

        // When
        val page = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)

        // Then
        val tied = listOf(tiedA, tiedB).sortedByDescending { it.id.value.toString() }
        assertThat(page.items.map { it.id }).containsExactly(latest.id, tied[0].id, tied[1].id, oldest.id)
        assertThat(page.totalElements).isEqualTo(4)
        assertThat(page.totalPages).isEqualTo(1)
    }

    @Test
    fun given45Entries_whenFindPageByPages_thenReturnsEachOnceInOrder() {
        // Given
        val base = Instant.parse("2026-10-01T00:00:00Z")
        val entries =
            (0 until 45).map {
                newEntry(occurredAt = base.plusSeconds(it * 60L).toString())
                    .also { entry -> insert(entry, IdempotencyKey(UUID.randomUUID())) }
            }

        // When
        val pages = (0..3).map { this.repository.findPage(this.ownerId, EntryFilters(), it, 20) }

        // Then
        assertThat(pages.map { it.items.size }).containsExactly(20, 20, 5, 0)
        assertThat(pages.flatMap { it.items }.map { it.id }).containsExactlyElementsOf(entries.reversed().map { it.id })
        assertThat(pages.map { it.totalElements }.toSet()).containsExactly(45L)
        assertThat(pages.map { it.totalPages }.toSet()).containsExactly(3)
        assertThat(pages.map { it.page }).containsExactly(0, 1, 2, 3)
    }

    @Test
    fun givenEntriesWithTags_whenFindPage_thenEachComesWithItsTags() {
        // Given
        val grammar = newTag("Grammar")
        val verbs = newTag("Verbs")
        val tagged =
            newEntry(
                explanation = Explanation.of("x"),
                tags = setOf(grammar, verbs),
                occurredAt = "2026-10-15T10:00:00Z",
            )
        val plain = newEntry(occurredAt = "2026-10-14T10:00:00Z")
        insert(tagged, IdempotencyKey(UUID.randomUUID()))
        insert(plain, IdempotencyKey(UUID.randomUUID()))

        // When
        val page = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)

        // Then
        assertThat(page.items.map { it.id }).containsExactly(tagged.id, plain.id)
        assertThat(page.items[0].tagIds).containsExactlyInAnyOrder(grammar.id, verbs.id)
        assertThat(page.items[1].tagIds).isEmpty()
    }

    @Test
    fun givenEntriesOfAnotherOwner_whenFindPage_thenNeitherReturnsNorCountsThem() {
        // Given
        val mine = newEntry()
        insert(mine, IdempotencyKey(UUID.randomUUID()))
        insert(newEntry(owner = OwnerId(UUID.randomUUID())), IdempotencyKey(UUID.randomUUID()))

        // When
        val page = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)

        // Then
        assertThat(page.items.map { it.id }).containsExactly(mine.id)
        assertThat(page.totalElements).isEqualTo(1)
    }

    @Test
    fun givenEntriesInAndOutOfClasses_whenFindPage_thenListsBoth() {
        // Given
        val inClass = newEntry(classSession = newSession(), occurredAt = "2026-10-15T10:00:00Z")
        val withoutClass = newEntry(occurredAt = "2026-10-14T10:00:00Z")
        insert(inClass, IdempotencyKey(UUID.randomUUID()))
        insert(withoutClass, IdempotencyKey(UUID.randomUUID()))

        // When
        val page = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)

        // Then
        assertThat(page.items.map { it.classSessionId }).containsExactly(inClass.classSessionId, null)
    }

    @Test
    fun givenPageWithData_whenFindPage_thenRunsThreeStatementsAndTwoWhenEmpty() {
        // Given
        val tag = newTag("Grammar")
        repeat(5) {
            insert(newEntry(explanation = Explanation.of("x"), tags = setOf(tag)), IdempotencyKey(UUID.randomUUID()))
        }
        val statistics = this.entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.isStatisticsEnabled = true
        statistics.clear()

        // When
        val full = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)
        val withData = statistics.prepareStatementCount
        statistics.clear()
        val empty = this.repository.findPage(this.ownerId, EntryFilters(), 5, 20)
        val withoutData = statistics.prepareStatementCount
        statistics.isStatisticsEnabled = false

        // Then
        assertThat(full.items).hasSize(5)
        assertThat(empty.items).isEmpty()
        assertThat(withData).isEqualTo(3)
        assertThat(withoutData).isEqualTo(2)
    }

    @Test
    fun givenDeletedEntry_whenFindPage_thenNeitherReturnsNorCountsIt() {
        // Given
        val kept = newEntry()
        val deleted = newEntry()
        insert(kept, IdempotencyKey(UUID.randomUUID()))
        insert(deleted, IdempotencyKey(UUID.randomUUID()))
        markDeleted(deleted)

        // When
        val page = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)

        // Then
        assertThat(page.items.map { it.id }).containsExactly(kept.id)
        assertThat(page.totalElements).isEqualTo(1)
    }

    private fun insertFourCases(owner: OwnerId = this.ownerId): List<Entry> {
        val tag = newTag("Gramática")
        val noExplanation = newEntry(owner, tags = setOf(tag), occurredAt = "2026-10-10T10:00:00Z")
        val noTags = newEntry(owner, explanation = Explanation.of("x"), occurredAt = "2026-10-11T10:00:00Z")
        val neither = newEntry(owner, occurredAt = "2026-10-12T10:00:00Z")
        val complete = newEntry(owner, Explanation.of("x"), setOf(tag), occurredAt = "2026-10-13T10:00:00Z")
        return listOf(noExplanation, noTags, neither, complete).onEach { insert(it, IdempotencyKey(UUID.randomUUID())) }
    }

    @Test
    fun givenFourCases_whenFindPageWithPending_thenFiltersAndCountsMatch() {
        // Given
        val (noExplanation, noTags, neither, complete) = insertFourCases()
        insertFourCases(OwnerId(UUID.randomUUID()))

        // When
        val pending = this.repository.findPage(this.ownerId, EntryFilters(pending = true), 0, 20)
        val done = this.repository.findPage(this.ownerId, EntryFilters(pending = false), 0, 20)
        val all = this.repository.findPage(this.ownerId, EntryFilters(), 0, 20)

        // Then
        assertThat(pending.items.map { it.id }).containsExactly(neither.id, noTags.id, noExplanation.id)
        assertThat(done.items.map { it.id }).containsExactly(complete.id)
        assertThat(all.totalElements).isEqualTo(4)
        assertThat(this.repository.count(this.ownerId, EntryFilters(pending = true))).isEqualTo(pending.totalElements)
        assertThat(this.repository.count(this.ownerId, EntryFilters(pending = false))).isEqualTo(done.totalElements)
        assertThat(this.repository.count(this.ownerId, EntryFilters())).isEqualTo(all.totalElements)
        assertThat(pending.items.map { it.isPending }).allMatch { it }
    }

    @Test
    fun givenFortyFivePending_whenFindPageWithPending_thenPagesNeitherRepeatNorLoseAny() {
        // Given
        repeat(45) { insert(newEntry(occurredAt = "2026-10-14T10:00:00Z"), IdempotencyKey(UUID.randomUUID())) }

        // When
        val pages = (0..2).map { this.repository.findPage(this.ownerId, EntryFilters(pending = true), it, 20) }

        // Then
        assertThat(pages.flatMap { page -> page.items.map { it.id } }).doesNotHaveDuplicates().hasSize(45)
        assertThat(pages.map { it.totalElements }).containsOnly(45L)
        assertThat(pages.map { it.totalPages }).containsOnly(3)
    }

    @Test
    fun givenPendingFilter_whenCount_thenIsASingleStatement() {
        // Given
        insertFourCases()
        val statistics = this.entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.isStatisticsEnabled = true
        statistics.clear()

        // When
        val count = this.repository.count(this.ownerId, EntryFilters(pending = true))
        val statements = statistics.prepareStatementCount
        statistics.isStatisticsEnabled = false

        // Then
        assertThat(count).isEqualTo(3)
        assertThat(statements).isEqualTo(1)
    }

    @Test
    fun givenDeletedPendingEntry_whenFindPageOrCountWithPending_thenNeitherReturnsNorCountsIt() {
        // Given
        val kept = newEntry()
        val deleted = newEntry()
        insert(kept, IdempotencyKey(UUID.randomUUID()))
        insert(deleted, IdempotencyKey(UUID.randomUUID()))
        markDeleted(deleted)

        // When
        val page = this.repository.findPage(this.ownerId, EntryFilters(pending = true), 0, 20)
        val count = this.repository.count(this.ownerId, EntryFilters(pending = true))

        // Then
        assertThat(page.items.map { it.id }).containsExactly(kept.id)
        assertThat(count).isEqualTo(1)
    }

    private val madrid = ZoneId.of("Europe/Madrid")

    private fun october() = OccurrencePeriod.of(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), this.madrid)

    private fun insertAll(vararg entries: Entry) = entries.forEach { insert(it, IdempotencyKey(UUID.randomUUID())) }

    private fun assertFound(
        filters: EntryFilters,
        vararg expected: Entry,
    ) {
        val page = this.repository.findPage(this.ownerId, filters, 0, 50)
        assertThat(page.items.map { it.id }).containsExactly(*expected.map { it.id }.toTypedArray())
        assertThat(page.totalElements).isEqualTo(expected.size.toLong())
        assertThat(this.repository.count(this.ownerId, filters)).isEqualTo(page.totalElements)
    }

    @Test
    fun givenEntriesAroundTheLimitsOfOctoberInMadrid_whenFindPageWithPeriod_thenOnlyThoseOfOctober() {
        // Given
        val lastOfSeptember = newEntry(occurredAt = "2026-09-30T21:30:00Z")
        val octoberMidnight = newEntry(occurredAt = "2026-09-30T22:00:00Z")
        val firstOfOctober = newEntry(occurredAt = "2026-09-30T22:10:00Z")
        val lastOfOctober = newEntry(occurredAt = "2026-10-31T22:50:00Z")
        val novemberMidnight = newEntry(occurredAt = "2026-10-31T23:00:00Z")
        val firstOfNovember = newEntry(occurredAt = "2026-10-31T23:05:00Z")
        insertAll(lastOfSeptember, octoberMidnight, firstOfOctober, lastOfOctober, novemberMidnight, firstOfNovember)

        // When / Then
        assertFound(EntryFilters(period = october()), lastOfOctober, firstOfOctober, octoberMidnight)
        assertFound(
            EntryFilters(period = OccurrencePeriod.of(LocalDate.of(2026, 10, 1), null, this.madrid)),
            firstOfNovember,
            novemberMidnight,
            lastOfOctober,
            firstOfOctober,
            octoberMidnight,
        )
        assertFound(
            EntryFilters(period = OccurrencePeriod.of(null, LocalDate.of(2026, 10, 31), this.madrid)),
            lastOfOctober,
            firstOfOctober,
            octoberMidnight,
            lastOfSeptember,
        )
    }

    @Test
    fun givenBothTypes_whenFindPageWithType_thenOnlyThatType() {
        // Given
        val error = newEntry(occurredAt = "2026-10-10T10:00:00Z")
        val improvement = newEntry(occurredAt = "2026-10-11T10:00:00Z", type = EntryType.IMPROVEMENT)
        insertAll(error, improvement)

        // When / Then
        assertFound(EntryFilters(type = EntryType.ERROR), error)
        assertFound(EntryFilters(type = EntryType.IMPROVEMENT), improvement)
        assertFound(EntryFilters(), improvement, error)
    }

    @Test
    fun givenEntriesWithSeveralTags_whenFindPageWithTags_thenAnyOfThemOnceEach() {
        // Given
        val grammar = newTag("Gramática")
        val tenses = newTag("Tiempos verbales")
        val prepositions = newTag("Preposiciones")
        val withGrammar = newEntry(tags = setOf(grammar), occurredAt = "2026-10-10T10:00:00Z")
        val withTenses = newEntry(tags = setOf(tenses), occurredAt = "2026-10-11T10:00:00Z")
        val withBoth = newEntry(tags = setOf(grammar, tenses), occurredAt = "2026-10-12T10:00:00Z")
        val withPrepositions = newEntry(tags = setOf(prepositions), occurredAt = "2026-10-13T10:00:00Z")
        val untagged = newEntry(occurredAt = "2026-10-14T10:00:00Z")
        insertAll(withGrammar, withTenses, withBoth, withPrepositions, untagged)

        // When / Then
        assertFound(EntryFilters(tagIds = setOf(grammar.id, tenses.id)), withBoth, withTenses, withGrammar)
        assertFound(EntryFilters(tagIds = setOf(TagId(UUID.randomUUID()))))
    }

    @Test
    fun givenUntaggedEntries_whenFindPageUntagged_thenAloneOrAlongsideTheTagsAskedFor() {
        // Given
        val grammar = newTag("Gramática")
        val deletedTag = newTag("Artículos")
        val withGrammar = newEntry(tags = setOf(grammar), occurredAt = "2026-10-10T10:00:00Z")
        val onlyDeletedTag = newEntry(tags = setOf(deletedTag), occurredAt = "2026-10-11T10:00:00Z")
        val untaggedError = newEntry(occurredAt = "2026-10-12T10:00:00Z")
        val untaggedImprovement = newEntry(occurredAt = "2026-10-13T10:00:00Z", type = EntryType.IMPROVEMENT)
        val earlier = newEntry(occurredAt = "2026-09-20T10:00:00Z")
        insertAll(withGrammar, onlyDeletedTag, untaggedError, untaggedImprovement, earlier)
        this.transactionTemplate.executeWithoutResult {
            this.tagRepository.saveAll(listOf(deletedTag.delete(Instant.now())))
        }

        // When / Then
        assertFound(EntryFilters(untagged = true), untaggedImprovement, untaggedError, earlier)
        assertFound(
            EntryFilters(tagIds = setOf(grammar.id), untagged = true),
            untaggedImprovement,
            untaggedError,
            withGrammar,
            earlier,
        )
        assertFound(
            EntryFilters(
                untagged = true,
                type = EntryType.ERROR,
                period = OccurrencePeriod(Instant.parse("2026-10-01T00:00:00Z"), null),
            ),
            untaggedError,
        )
    }

    @Test
    fun givenEntriesInAndOutOfClasses_whenFindPageWithClassSession_thenOnlyThatClassOrNone() {
        // Given
        val finished = newFinishedSession()
        val active = newSession()
        val inFinished = newEntry(classSession = finished, occurredAt = "2026-10-10T10:00:00Z")
        val inActive = newEntry(classSession = active, occurredAt = "2026-10-11T10:00:00Z")
        val withoutClass = newEntry(occurredAt = "2026-10-12T10:00:00Z")
        insertAll(inFinished, inActive, withoutClass)

        // When / Then
        assertFound(EntryFilters(classSession = ClassSessionFilter.Of(finished.id)), inFinished)
        assertFound(EntryFilters(classSession = ClassSessionFilter.None), withoutClass)
        assertFound(EntryFilters(classSession = ClassSessionFilter.Of(ClassSessionId.new())))
    }

    @Test
    fun givenEveryFilterTogether_whenFindPage_thenOnlyEntriesMatchingAllOfThemMostRecentFirst() {
        // Given
        val grammar = newTag("Gramática")
        val match = { at: String -> newEntry(tags = setOf(grammar), occurredAt = at) }
        val older = match("2026-10-10T10:00:00Z")
        val newer = match("2026-10-20T10:00:00Z")
        val complete =
            newEntry(explanation = Explanation.of("x"), tags = setOf(grammar), occurredAt = "2026-10-11T10:00:00Z")
        val improvement =
            newEntry(tags = setOf(grammar), occurredAt = "2026-10-12T10:00:00Z", type = EntryType.IMPROVEMENT)
        val untagged = newEntry(occurredAt = "2026-10-13T10:00:00Z")
        val inSeptember = match("2026-09-20T10:00:00Z")
        val inClass = newEntry(tags = setOf(grammar), classSession = newSession(), occurredAt = "2026-10-14T10:00:00Z")
        val deleted = match("2026-10-15T10:00:00Z")
        insertAll(older, newer, complete, improvement, untagged, inSeptember, inClass, deleted)
        markDeleted(deleted)
        insertAll(newEntry(OwnerId(UUID.randomUUID()), tags = setOf(grammar), occurredAt = "2026-10-16T10:00:00Z"))

        // When / Then
        assertFound(
            EntryFilters(
                pending = true,
                period = october(),
                type = EntryType.ERROR,
                tagIds = setOf(grammar.id),
                classSession = ClassSessionFilter.None,
            ),
            newer,
            older,
        )
    }

    @Test
    fun given45FilteredEntries_whenFindPageByPages_thenNeitherRepeatNorLoseAny() {
        // Given
        val grammar = newTag("Gramática")
        val tenses = newTag("Tiempos verbales")
        val base = Instant.parse("2026-10-01T10:00:00Z")
        val entries =
            (0 until 45).map {
                newEntry(tags = setOf(grammar, tenses), occurredAt = base.plusSeconds(it * 60L).toString())
            }
        insertAll(*entries.toTypedArray(), newEntry(type = EntryType.IMPROVEMENT, tags = setOf(grammar)))
        val filters = EntryFilters(period = october(), type = EntryType.ERROR, tagIds = setOf(grammar.id, tenses.id))

        // When
        val pages = (0..2).map { this.repository.findPage(this.ownerId, filters, it, 20) }

        // Then
        assertThat(
            pages.flatMap { page ->
                page.items.map { it.id }
            },
        ).containsExactlyElementsOf(entries.reversed().map { it.id })
        assertThat(pages.map { it.totalElements }).containsOnly(45L)
        assertThat(pages.map { it.totalPages }).containsOnly(3)
        assertThat(this.repository.count(this.ownerId, filters)).isEqualTo(45)
    }

    @Test
    @ExtendWith(OutputCaptureExtension::class)
    fun givenTagFilter_whenCount_thenUsesAnExistsSubqueryOnEntryTag(output: CapturedOutput) {
        // Given
        val logging = LoggingSystem.get(javaClass.classLoader)
        logging.setLogLevel(SQL_LOGGER, LogLevel.DEBUG)

        // When
        try {
            this.repository.count(this.ownerId, EntryFilters(tagIds = setOf(TagId(UUID.randomUUID()))))
        } finally {
            logging.setLogLevel(SQL_LOGGER, null)
        }

        // Then
        val sql =
            output.all
                .lines()
                .last { it.contains("count(") }
                .lowercase()
        assertThat(sql).contains("exists(").contains("entry_tag").doesNotContain(" join ")
    }

    @Test
    fun givenPeriodFilter_whenExplained_thenUsesTheOwnerAndOccurredAtIndex() {
        // When
        val plan =
            this.transactionTemplate.execute {
                this.jdbcTemplate.execute("SET LOCAL enable_seqscan = off")
                this.jdbcTemplate.queryForList(
                    """
                    EXPLAIN SELECT id FROM lessoner.entry
                    WHERE owner_id = ? AND occurred_at >= ? AND occurred_at < ? AND deleted_at IS NULL
                    ORDER BY occurred_at DESC, created_at DESC, id DESC
                    """.trimIndent(),
                    String::class.java,
                    this.ownerId.value,
                    Timestamp.from(checkNotNull(october().start)),
                    Timestamp.from(checkNotNull(october().end)),
                )
            }

        // Then
        assertThat(checkNotNull(plan).joinToString("\n")).contains("ix_entry_owner_occurred_at")
    }

    private fun searchEntry(
        original: String,
        corrected: String = "Nothing to see",
        explanation: String? = null,
        tags: Set<Tag> = emptySet(),
        classSession: ClassSession? = null,
        occurredAt: String = "2026-10-14T10:00:00Z",
        owner: OwnerId = this.ownerId,
    ) = Entry.register(
        owner,
        EntryText.of(original),
        EntryText.of(corrected),
        Explanation.ofNullable(explanation),
        tags.map { it.id }.toSet(),
        classSession,
        Instant.parse(occurredAt),
    )

    private fun namedTag(
        name: String,
        owner: OwnerId = this.ownerId,
    ) = Tag
        .create(owner, TagName.of(name), Instant.now())
        .also { this.transactionTemplate.executeWithoutResult { _ -> this.tagRepository.saveAll(listOf(it)) } }

    private fun titledSession(
        title: String?,
        owner: OwnerId = this.ownerId,
    ) = ClassSession(
        ClassSessionId.new(),
        owner,
        title?.let(ClassSessionTitle::of),
        null,
        Instant.parse("2026-10-14T09:00:00Z"),
        Instant.parse("2026-10-14T10:00:00Z"),
    ).also { this.transactionTemplate.executeWithoutResult { _ -> this.classSessionRepository.save(it) } }

    private fun searching(q: String) = EntryFilters(search = EntrySearch.of(q))

    @Test
    fun givenEntriesMatchingInEachPlace_whenFindPageWithSearch_thenFindsEachOne() {
        // Given
        val prepositions = namedTag("Preposiciones")
        val sarah = titledSession("Clase con Sarah")
        val inOriginal = searchEntry("It is expected that the guys will come.", occurredAt = "2026-10-10T10:00:00Z")
        val inCorrected =
            searchEntry("The bridge was build.", "The bridge was built in 1990.", occurredAt = "2026-10-11T10:00:00Z")
        val inExplanation =
            searchEntry("I live here from 2010.", explanation = "Con «since» la acción sigue hasta hoy.")
        val inTag = searchEntry("I am agree", tags = setOf(prepositions), occurredAt = "2026-10-12T10:00:00Z")
        val inClass = searchEntry("I am agree", classSession = sarah, occurredAt = "2026-10-13T10:00:00Z")
        insertAll(inOriginal, inCorrected, inExplanation, inTag, inClass)

        // When / Then
        assertFound(searching("EXPECTED"), inOriginal)
        assertFound(searching("built"), inCorrected)
        assertFound(searching("since"), inExplanation)
        assertFound(searching("prepo"), inTag)
        assertFound(searching("sarah"), inClass)
        assertFound(searching("phrasal verb"))
    }

    @Test
    fun givenEntriesInTitledAndUntitledClasses_whenFindPageWithSearch_thenOnlyTheTitledOnes() {
        // Given
        val sarah = titledSession("Clase con Sarah")
        val first = searchEntry("One", classSession = sarah, occurredAt = "2026-10-10T10:00:00Z")
        val second = searchEntry("Two", classSession = sarah, occurredAt = "2026-10-11T10:00:00Z")
        insertAll(
            first,
            second,
            searchEntry("Three", classSession = titledSession(null)),
            searchEntry("Four"),
        )

        // When / Then
        assertFound(searching("sarah"), second, first)
    }

    @Test
    fun givenEntryMatchingInSeveralPlaces_whenFindPageWithSearch_thenListsAndCountsItOnce() {
        // Given
        val entry =
            searchEntry(
                "I expected it",
                tags = setOf(namedTag("Expected forms"), namedTag("Expected verbs")),
                classSession = titledSession("Expected class"),
            )
        insertAll(entry)

        // When / Then
        assertFound(searching("expected"), entry)
    }

    @Test
    fun givenSearchAndOtherFilters_whenFindPage_thenCombinesThem() {
        // Given
        val tag = namedTag("Grammar")
        val pendingOne = searchEntry("It is expected", tags = setOf(tag), occurredAt = "2026-10-10T10:00:00Z")
        val complete =
            searchEntry("It is expected", explanation = "x", tags = setOf(tag), occurredAt = "2026-10-11T10:00:00Z")
        val inSeptember = searchEntry("It is expected", occurredAt = "2026-09-11T10:00:00Z")
        insertAll(pendingOne, complete, inSeptember, searchEntry("Other", occurredAt = "2026-10-12T10:00:00Z"))
        val search = EntrySearch.of("expected")

        // When / Then
        assertFound(EntryFilters(pending = true, period = october(), search = search), pendingOne)
        assertFound(EntryFilters(tagIds = setOf(tag.id), search = search), complete, pendingOne)
    }

    @Test
    fun givenExactAndTypoMatches_whenFindPageWithSearch_thenKeepsTheOrderByDate() {
        // Given
        val oldest = searchEntry("I will receive it.", occurredAt = "2026-10-10T10:00:00Z")
        val middle = searchEntry("I recieve it.", occurredAt = "2026-10-11T10:00:00Z")
        val newest = searchEntry("I received it.", occurredAt = "2026-10-12T10:00:00Z")
        insertAll(oldest, middle, newest, searchEntry("I believe it.", occurredAt = "2026-10-13T10:00:00Z"))

        // When / Then
        assertFound(searching("recieve"), newest, middle, oldest)
    }

    @Test
    fun givenToleranceLimits_whenFindPageWithSearch_thenOnlyModerateTypos() {
        // Given
        val cat = searchEntry("The cat is black.")
        insertAll(cat, searchEntry("I will receive it tomorrow."))

        // When / Then
        assertFound(searching("car"))
        assertFound(searching("reseeve"))
        assertFound(searching("cat"), cat)
    }

    @Test
    fun givenOtherOwnerAndDeletedEntries_whenFindPageWithSearch_thenLeavesThemOut() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        val mine = searchEntry("Expected one", occurredAt = "2026-10-10T10:00:00Z")
        val deleted = searchEntry("Expected two", occurredAt = "2026-10-11T10:00:00Z")
        insertAll(
            mine,
            deleted,
            searchEntry(
                "Expected three",
                tags = setOf(namedTag("Expected", other)),
                classSession = titledSession("Expected", other),
                owner = other,
            ),
        )
        markDeleted(deleted)

        // When / Then
        assertFound(searching("expected"), mine)
    }

    @Test
    fun given25MatchingEntries_whenFindPageWithSearchByPages_thenNeitherRepeatNorLoseAny() {
        // Given
        val base = Instant.parse("2026-10-01T10:00:00Z")
        val entries =
            (0 until 25).map {
                searchEntry(
                    "Expected $it",
                    occurredAt = base.plusSeconds(it * 60L).toString(),
                )
            }
        insertAll(*entries.toTypedArray(), searchEntry("Nothing"))

        // When
        val pages = (0..2).map { this.repository.findPage(this.ownerId, searching("expectd"), it, 10) }

        // Then
        assertThat(pages.flatMap { page -> page.items.map { it.id } })
            .containsExactlyElementsOf(entries.reversed().map { it.id })
        assertThat(pages.map { it.totalElements }).containsOnly(25L)
    }

    @Test
    fun givenSearch_whenFindPage_thenRunsTheSameStatementsAsWithoutIt() {
        // Given
        val tag = namedTag("Grammar")
        repeat(3) { insertAll(searchEntry("Expected $it", tags = setOf(tag))) }
        val statistics = this.entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.isStatisticsEnabled = true
        statistics.clear()

        // When
        val found = this.repository.findPage(this.ownerId, searching("expected"), 0, 20)
        val statements = statistics.prepareStatementCount
        statistics.isStatisticsEnabled = false

        // Then
        assertThat(found.items).hasSize(3)
        assertThat(statements).isEqualTo(3)
    }

    @Test
    @ExtendWith(OutputCaptureExtension::class)
    fun givenSearch_whenCount_thenUsesSubqueriesInsteadOfJoins(output: CapturedOutput) {
        // Given
        val logging = LoggingSystem.get(javaClass.classLoader)
        logging.setLogLevel(SQL_LOGGER, LogLevel.DEBUG)

        // When
        try {
            this.repository.count(this.ownerId, searching("expected"))
        } finally {
            logging.setLogLevel(SQL_LOGGER, null)
        }

        // Then
        val sql =
            output.all
                .lines()
                .last { it.contains("count(") }
                .lowercase()
        assertThat(sql)
            .contains("lessoner_text_matches(")
            .contains("exists(")
            .contains("entry_tag")
            .contains("class_session")
            .doesNotContain(" join ")
    }

    private companion object {
        const val SQL_LOGGER = "org.hibernate.SQL"
    }
}
