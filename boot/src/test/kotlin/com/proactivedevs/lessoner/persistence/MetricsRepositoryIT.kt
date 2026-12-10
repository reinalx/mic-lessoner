package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.metrics.PeriodCounts
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

@IntegrationTest
class MetricsRepositoryIT {
    @Autowired
    private lateinit var repository: MetricsRepository

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var classSessionRepository: ClassSessionRepository

    @Autowired
    private lateinit var tagRepository: TagRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private val owner = OwnerId(UUID.randomUUID())
    private val start = Instant.parse("2026-11-30T23:00:00Z")
    private val end = Instant.parse("2026-12-10T23:00:00Z")
    private val inside = Instant.parse("2026-12-05T10:00:00Z")
    private val before = start.minusSeconds(1)

    private fun entry(
        occurredAt: Instant = this.inside,
        type: EntryType = EntryType.ERROR,
        classSession: ClassSession? = null,
        ownerId: OwnerId = this.owner,
        tags: Set<Tag> = emptySet(),
    ): Entry =
        Entry
            .register(
                ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                tags.map { it.id }.toSet(),
                classSession,
                occurredAt,
                type = type,
            ).also {
                this.transactionTemplate.executeWithoutResult { _ ->
                    this.entryRepository.insertIfAbsent(
                        it,
                        IdempotencyKey(UUID.randomUUID()),
                        RequestFingerprint.of(it.id.value.toString()),
                    )
                }
            }

    private fun classSession(
        startedAt: Instant = this.inside,
        finished: Boolean = true,
        ownerId: OwnerId = this.owner,
    ): ClassSession =
        ClassSession(
            ClassSessionId.new(),
            ownerId,
            null,
            null,
            startedAt,
            if (finished) startedAt.plusSeconds(3600) else null,
        ).also(this.classSessionRepository::save)

    private fun tag(
        name: String,
        ownerId: OwnerId = this.owner,
    ): Tag =
        Tag
            .create(ownerId, TagName.of(name), this.inside)
            .also { this.transactionTemplate.executeWithoutResult { _ -> this.tagRepository.saveAll(listOf(it)) } }

    private fun countByTag() = this.repository.countErrorsByTag(this.owner, this.start, this.end)

    private fun count() = this.repository.countBetween(this.owner, this.start, this.end)

    @Test
    fun givenNothingRegistered_whenCountBetween_thenEverythingIsZero() {
        // When
        val counts = count()

        // Then
        assertThat(counts).isEqualTo(PeriodCounts(0, 0, 0, 0))
    }

    @Test
    fun givenEntriesAroundTheBounds_whenCountBetween_thenCountsThoseFromStartAndBeforeEnd() {
        // Given
        entry(occurredAt = before)
        entry(occurredAt = start)
        entry(occurredAt = end.minusSeconds(1))
        entry(occurredAt = end)
        entry(type = EntryType.IMPROVEMENT)

        // When
        val counts = count()

        // Then
        assertThat(counts).isEqualTo(PeriodCounts(2, 1, 0, 0))
    }

    @Test
    fun givenClassesInEveryState_whenCountBetween_thenAveragesOnlyTheFinishedOnesThatStartInTheRange() {
        // Given
        val finished = classSession()
        classSession()
        val inProgress = classSession(finished = false)
        val earlier = classSession(startedAt = before)
        classSession(startedAt = end)
        entry(classSession = finished)
        entry(classSession = finished, type = EntryType.IMPROVEMENT)
        entry(classSession = inProgress)
        entry(classSession = earlier)
        entry()

        // When
        val counts = count()

        // Then
        assertThat(counts).isEqualTo(PeriodCounts(4, 1, 2, 1))
    }

    @Test
    fun givenErrorsOfACountedClassOutsideTheRange_whenCountBetween_thenTheyBelongToTheClass() {
        // Given
        val lastNight = classSession(startedAt = end.minusSeconds(60))
        entry(occurredAt = end.plusSeconds(60), classSession = lastNight)

        // When
        val counts = count()

        // Then
        assertThat(counts).isEqualTo(PeriodCounts(0, 0, 1, 1))
    }

    @Test
    fun givenADeletedError_whenCountBetween_thenItDoesNotCount() {
        // Given
        val finished = classSession()
        val deleted = entry(classSession = finished)
        this.transactionTemplate.executeWithoutResult { this.entryRepository.markDeleted(owner, deleted.id, inside) }

        // When
        val counts = count()

        // Then
        assertThat(counts).isEqualTo(PeriodCounts(0, 0, 1, 0))
    }

    @Test
    fun givenAnotherOwnersData_whenCountBetween_thenIgnoresIt() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        val theirs = classSession(ownerId = other)
        entry(classSession = theirs, ownerId = other)
        entry(type = EntryType.IMPROVEMENT, ownerId = other)

        // When
        val counts = count()

        // Then
        assertThat(counts).isEqualTo(PeriodCounts(0, 0, 0, 0))
    }

    @Test
    fun givenNothingRegistered_whenFirstActivityAt_thenThereIsNone() {
        // When
        val firstActivity = this.repository.firstActivityAt(this.owner)

        // Then
        assertThat(firstActivity).isNull()
    }

    @Test
    fun givenAnEntryBeforeAnyClass_whenFirstActivityAt_thenReturnsWhenItHappened() {
        // Given
        entry(occurredAt = before)
        classSession()

        // When
        val firstActivity = this.repository.firstActivityAt(this.owner)

        // Then
        assertThat(firstActivity).isEqualTo(before)
    }

    @Test
    fun givenAClassWithoutEntriesBeforeAnyEntry_whenFirstActivityAt_thenReturnsWhenItStarted() {
        // Given
        classSession(startedAt = before, finished = false)
        entry()

        // When
        val firstActivity = this.repository.firstActivityAt(this.owner)

        // Then
        assertThat(firstActivity).isEqualTo(before)
    }

    @Test
    fun givenOlderDeletedOrForeignData_whenFirstActivityAt_thenIgnoresIt() {
        // Given
        val other = OwnerId(UUID.randomUUID())
        classSession(startedAt = before, ownerId = other)
        entry(occurredAt = before, ownerId = other)
        val deleted = entry(occurredAt = before)
        this.transactionTemplate.executeWithoutResult { this.entryRepository.markDeleted(owner, deleted.id, inside) }
        entry()

        // When
        val firstActivity = this.repository.firstActivityAt(this.owner)

        // Then
        assertThat(firstActivity).isEqualTo(inside)
    }

    @Test
    fun givenTaggedAndUntaggedErrors_whenCountErrorsByTag_thenCountsEachOneInEveryTagInTheRange() {
        // Given
        val grammar = tag("Gramática")
        val tenses = tag("Tiempos verbales")
        entry(occurredAt = start, tags = setOf(grammar, tenses))
        entry(occurredAt = end.minusSeconds(1), tags = setOf(grammar))
        entry(occurredAt = before, tags = setOf(grammar))
        entry(occurredAt = end, tags = setOf(grammar))
        entry(occurredAt = start)
        entry()
        entry(occurredAt = end)

        // When
        val counts = countByTag()

        // Then
        assertThat(counts).isEqualTo(TagErrorCounts(mapOf(grammar.id to 2, tenses.id to 1), 2))
    }

    @Test
    fun givenWhatDoesNotCount_whenCountErrorsByTag_thenIgnoresIt() {
        // Given
        val prepositions = tag("Preposiciones")
        val articles = tag("Artículos")
        val other = OwnerId(UUID.randomUUID())
        entry(type = EntryType.IMPROVEMENT, tags = setOf(prepositions))
        entry(type = EntryType.IMPROVEMENT)
        entry(tags = setOf(articles))
        val deletedTagged = entry(tags = setOf(prepositions))
        val deletedUntagged = entry()
        entry(ownerId = other, tags = setOf(tag("Gramática", other)))
        entry(ownerId = other)
        this.transactionTemplate.executeWithoutResult {
            this.tagRepository.saveAll(listOf(articles.delete(inside)))
            this.entryRepository.markDeleted(owner, deletedTagged.id, inside)
            this.entryRepository.markDeleted(owner, deletedUntagged.id, inside)
        }

        // When
        val counts = countByTag()

        // Then
        assertThat(counts).isEqualTo(TagErrorCounts(emptyMap(), 0))
    }
}
