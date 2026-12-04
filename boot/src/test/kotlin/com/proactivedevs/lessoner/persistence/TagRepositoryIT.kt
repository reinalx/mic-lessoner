package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@IntegrationTest
class TagRepositoryIT {
    @Autowired
    private lateinit var tagRepository: TagRepository

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private val now = Instant.parse("2026-10-14T10:15:30.123456Z")
    private val owner = OwnerId(UUID.randomUUID())

    private fun tag(
        name: String,
        ownerId: OwnerId = this.owner,
    ) = Tag.create(ownerId, TagName.of(name), TagColor.INDIGO, this.now)

    private fun save(vararg tags: Tag) =
        this.transactionTemplate.executeWithoutResult {
            this.tagRepository.saveAll(tags.toList())
        }

    private fun registerEntryWith(
        vararg tags: Tag,
        ownerId: OwnerId = this.owner,
    ): Entry {
        val entry =
            Entry.register(
                ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                tags.map { it.id }.toSet(),
                null,
                this.now,
            )
        this.transactionTemplate.execute {
            this.entryRepository.insertIfAbsent(
                entry,
                IdempotencyKey(UUID.randomUUID()),
                Entry.fingerprintOf(
                    entry.originalText,
                    entry.correctedText,
                    entry.explanation,
                    entry.tagIds,
                    ClassSessionRequest.Unspecified,
                ),
            )
        }
        return entry
    }

    private fun claim(ownerId: OwnerId) =
        checkNotNull(
            this.transactionTemplate.execute {
                this.tagRepository.claimInitialCatalog(ownerId, now)
            },
        )

    @Test
    fun givenOwner_whenClaimInitialCatalog_thenTrueTheFirstTimeAndFalseAfter() {
        assertThat(claim(owner)).isTrue()
        assertThat(claim(owner)).isFalse()
    }

    @Test
    fun givenSimultaneousClaims_whenClaimInitialCatalog_thenOnlyOneWins() {
        // Given
        val pool = Executors.newFixedThreadPool(5)

        // When
        val results =
            try {
                pool.invokeAll(List(5) { Callable { claim(owner) } }).map { it.get() }
            } finally {
                pool.shutdown()
            }

        // Then
        assertThat(results.count { it }).isEqualTo(1)
    }

    @Test
    fun givenTags_whenFindAllByIds_thenReturnsOnlyThoseOfTheOwner() {
        // Given
        val own = tag("Gramática")
        val other = tag("Vocabulario", OwnerId(UUID.randomUUID()))
        save(own, other)

        // When
        val found = this.tagRepository.findAllByIds(owner, setOf(own.id, other.id, TagId.new()))

        // Then
        assertThat(found).containsExactly(own)
    }

    @Test
    fun givenEntriesWithTags_whenFindUsages_thenCountsPerOwnerIncludingUnusedOnes() {
        // Given
        val used = tag("Preposiciones")
        val once = tag("Gramática")
        val unused = tag("Vocabulario")
        val strangerOwner = OwnerId(UUID.randomUUID())
        val strangerTag = tag("Ortografía", strangerOwner)
        save(used, once, unused, strangerTag)
        registerEntryWith(used, once)
        registerEntryWith(used)
        registerEntryWith(strangerTag, ownerId = strangerOwner)

        // When
        val usages = this.tagRepository.findUsages(owner, false).associate { it.tag.id to it.entries }

        // Then
        assertThat(usages).containsOnly(
            entry(used.id, 2L),
            entry(once.id, 1L),
            entry(unused.id, 0L),
        )
    }

    @Test
    fun givenDeletedEntry_whenFindUsages_thenItsTagsDoNotCountIt() {
        // Given
        val phrasalVerbs = tag("Phrasal verbs")
        save(phrasalVerbs)
        val deleted = registerEntryWith(phrasalVerbs)
        this.transactionTemplate.executeWithoutResult {
            this.entryRepository.markDeleted(owner, deleted.id, now)
        }

        // When
        val usages = this.tagRepository.findUsages(owner, false).associate { it.tag.id to it.entries }

        // Then
        assertThat(usages).containsOnly(entry(phrasalVerbs.id, 0L))
    }

    @Test
    fun givenExistingName_whenSaveSameNameWithOtherCase_thenRejectedForTheSameOwnerOnly() {
        // Given
        save(tag("Gramática"))

        // When / Then
        assertThatThrownBy { save(tag("gramática")) }.isInstanceOf(DataIntegrityViolationException::class.java)
        save(tag("gramática", OwnerId(UUID.randomUUID())))
    }

    @Test
    fun givenAccentedName_whenFindByName_thenIgnoresCaseAndAccentsAndIncludesDeletedOnes() {
        val grammar = tag("Gramática").delete(now)
        save(grammar)

        assertThat(this.tagRepository.findByName(owner, TagName.of("GRAMATICA"))).isEqualTo(grammar)
        assertThat(this.tagRepository.findByName(OwnerId(UUID.randomUUID()), grammar.name)).isNull()
    }

    @Test
    fun givenExistingName_whenSaveSameNameWithoutAccents_thenRejected() {
        save(tag("Gramática"))

        assertThatThrownBy { save(tag("Gramatica")) }.isInstanceOf(DataIntegrityViolationException::class.java)
    }

    @Test
    fun givenDeletedTag_whenFindUsages_thenSeparatedFromTheActiveOnes() {
        val active = tag("Gramática")
        val deleted = tag("Modismos").delete(now)
        save(active, deleted)
        registerEntryWith(deleted)

        assertThat(this.tagRepository.findUsages(owner, false).map { it.tag }).containsExactly(active)
        assertThat(this.tagRepository.findUsages(owner, true).map { it.tag to it.entries })
            .containsExactly(deleted to 1L)
        assertThat(this.tagRepository.countEntries(owner, deleted.id)).isEqualTo(1)
        assertThat(this.tagRepository.countEntries(OwnerId(UUID.randomUUID()), deleted.id)).isZero()
        assertThat(this.tagRepository.findById(owner, deleted.id)).isEqualTo(deleted)
        assertThat(this.tagRepository.findById(OwnerId(UUID.randomUUID()), deleted.id)).isNull()
    }

    private fun <K, V> entry(
        key: K,
        value: V,
    ) = org.assertj.core.api.Assertions
        .entry(key, value)
}
