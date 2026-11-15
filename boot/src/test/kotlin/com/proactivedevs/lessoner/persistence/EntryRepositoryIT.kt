package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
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
    private lateinit var transactionTemplate: TransactionTemplate

    private val ownerId = OwnerId(UUID.randomUUID())
    private val key = IdempotencyKey(UUID.randomUUID())

    private fun newEntry(
        owner: OwnerId = this.ownerId,
        explanation: Explanation? = null,
    ) = Entry.register(
        owner,
        EntryText.of("I have 30 years"),
        EntryText.of("I am 30 years old"),
        explanation,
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
}
