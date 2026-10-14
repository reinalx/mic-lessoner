package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryEdit
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.ExplanationEdit
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

@IntegrationTest
class EntryRepositoryIT {
    @Autowired
    private lateinit var repository: EntryRepository

    @Autowired
    private lateinit var tagRepository: TagRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private val ownerId = OwnerId(UUID.randomUUID())
    private val key = IdempotencyKey(UUID.randomUUID())

    private fun newTag(name: String) =
        Tag
            .create(this.ownerId, TagName.of("$name ${UUID.randomUUID()}".take(40)), TagColor.INDIGO, Instant.now())
            .also { this.transactionTemplate.executeWithoutResult { _ -> this.tagRepository.saveAll(listOf(it)) } }

    private fun newEntry(
        owner: OwnerId = this.ownerId,
        explanation: Explanation? = null,
        tags: Set<Tag> = emptySet(),
    ) = Entry.register(
        owner,
        EntryText.of("I have 30 years"),
        EntryText.of("I am 30 years old"),
        explanation,
        tags.map { it.id }.toSet(),
        Instant.parse("2026-10-14T10:15:30.123456Z"),
    )

    private fun insert(
        entry: Entry,
        key: IdempotencyKey = this.key,
    ) = checkNotNull(
        this.transactionTemplate.execute {
            this.repository.insertIfAbsent(
                entry,
                key,
                entry.registrationFingerprint(),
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
        assertThat(found?.fingerprint).isEqualTo(entry.registrationFingerprint())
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
        assertThat(found?.fingerprint).isEqualTo(entry.registrationFingerprint())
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
}
