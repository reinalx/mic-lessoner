package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@IntegrationTest
class PracticeRepositoryIT {
    @Autowired
    private lateinit var repository: PracticeRepository

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private val owner = OwnerId(UUID.randomUUID())
    private val otherOwner = OwnerId(UUID.randomUUID())
    private val madrid = ZoneId.of("Europe/Madrid")
    private val endOfToday = Instant.parse("2026-12-14T23:00:00Z")
    private val reviewedAt = Instant.parse("2026-12-01T10:00:00Z")

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.practice_test")
        this.jdbcTemplate.update("delete from lessoner.entry")
    }

    private fun entry(
        ownerId: OwnerId = this.owner,
        type: EntryType = EntryType.ERROR,
        createdAt: Instant = this.reviewedAt,
    ): Entry =
        Entry
            .register(
                ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                emptySet(),
                null,
                createdAt,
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

    private fun practiced(
        entry: Entry,
        dueAt: Instant,
        mastered: Boolean = false,
    ) {
        this.jdbcTemplate.update(
            "insert into lessoner.review_item (entry_id, owner_id, level, mastered, reviewed_at, due_at) " +
                "values (?, ?, 5, ?, ?, ?)",
            entry.id.value,
            entry.ownerId.value,
            mastered,
            Timestamp.from(this.reviewedAt),
            Timestamp.from(dueAt),
        )
    }

    private fun practiceTest(
        ownerId: OwnerId = this.owner,
        answered: Int = 0,
        lastAnsweredAt: Instant? = null,
        endedAt: Instant? = null,
    ): UUID =
        UUID.randomUUID().also {
            this.jdbcTemplate.update(
                "insert into lessoner.practice_test " +
                    "(id, owner_id, started_at, questions, answered, last_answered_at, ended_at) " +
                    "values (?, ?, ?, 20, ?, ?, ?)",
                it,
                ownerId.value,
                Timestamp.from(this.reviewedAt),
                answered,
                lastAnsweredAt?.let(Timestamp::from),
                endedAt?.let(Timestamp::from),
            )
        }

    private fun counts() = this.repository.countReviews(this.owner, this.endOfToday)

    @Test
    fun givenNoEntries_whenCountReviews_thenEverythingIsZero() {
        assertThat(counts()).isEqualTo(ReviewCounts(0, 0, 0, 0))
    }

    @Test
    fun givenNewDuePendingAndMasteredEntries_whenCountReviews_thenCountsEachKind() {
        // Given
        entry()
        entry(type = EntryType.IMPROVEMENT)
        practiced(entry(), dueAt = this.endOfToday.minusSeconds(1))
        practiced(entry(), dueAt = this.endOfToday.minusSeconds(86400 * 5))
        practiced(entry(), dueAt = this.endOfToday)
        practiced(entry(), dueAt = this.endOfToday.plusSeconds(86400 * 30), mastered = true)
        practiced(entry(), dueAt = this.endOfToday.minusSeconds(1), mastered = true)
        entry(ownerId = this.otherOwner)

        // When
        val counts = counts()

        // Then
        assertThat(counts).isEqualTo(ReviewCounts(total = 7, new = 2, recall = 3, mastered = 2))
    }

    @Test
    fun givenADeletedEntry_whenCountReviews_thenItIsLeftOutUntilItIsRestored() {
        // Given
        val practiced = entry().also { practiced(it, dueAt = this.endOfToday.plusSeconds(86400), mastered = true) }
        entry()
        this.transactionTemplate.executeWithoutResult {
            this.entryRepository.markDeleted(this.owner, practiced.id, this.reviewedAt)
        }

        // When
        val whileDeleted = counts()
        this.transactionTemplate.executeWithoutResult { this.entryRepository.restore(this.owner, practiced.id) }
        val restored = counts()

        // Then
        assertThat(whileDeleted).isEqualTo(ReviewCounts(total = 1, new = 1, recall = 0, mastered = 0))
        assertThat(restored).isEqualTo(ReviewCounts(total = 2, new = 1, recall = 0, mastered = 1))
    }

    @Test
    fun givenAPurgedEntry_whenItIsDeletedForGood_thenItsReviewItemDisappears() {
        // Given
        val purged = entry().also { practiced(it, dueAt = this.endOfToday) }
        this.jdbcTemplate.update("delete from lessoner.entry where id = ?", purged.id.value)

        // When
        val remaining = this.jdbcTemplate.queryForObject("select count(*) from lessoner.review_item", Long::class.java)

        // Then
        assertThat(remaining).isZero()
    }

    @Test
    fun givenEntriesDueOnSeveralDays_whenNextReview_thenGivesTheFirstDayAndItsEntriesInTheZone() {
        // Given
        val nextDayStart = this.endOfToday
        practiced(entry(), dueAt = nextDayStart.plusSeconds(60))
        practiced(entry(), dueAt = nextDayStart.plusSeconds(86400 - 1))
        practiced(entry(), dueAt = nextDayStart.plusSeconds(86400))
        practiced(entry(ownerId = this.otherOwner), dueAt = nextDayStart)

        // When
        val next = this.repository.nextReview(this.owner, this.endOfToday, this.madrid)

        // Then
        assertThat(next).isEqualTo(NextReview(LocalDate.of(2026, 12, 15), 2))
    }

    @Test
    fun givenNothingDueLater_whenNextReview_thenIsNull() {
        practiced(entry(), dueAt = this.endOfToday.minusSeconds(1))

        assertThat(this.repository.nextReview(this.owner, this.endOfToday, this.madrid)).isNull()
    }

    @Test
    fun givenFinishedAndInProgressTests_whenFindTestInProgress_thenOnlyTheOpenOneOfTheOwnerIsReturned() {
        // Given
        practiceTest(endedAt = this.reviewedAt.plusSeconds(60))
        val open = practiceTest(answered = 7)
        practiceTest(ownerId = this.otherOwner, answered = 3)

        // When
        val progress = this.repository.findTestInProgress(this.owner)

        // Then
        assertThat(progress).isEqualTo(PracticeTestProgress(PracticeTestId(open), 7, 20))
    }

    @Test
    fun givenNoOpenTest_whenFindTestInProgress_thenIsNull() {
        practiceTest(endedAt = this.reviewedAt.plusSeconds(60))

        assertThat(this.repository.findTestInProgress(this.owner)).isNull()
    }

    @Test
    fun givenFinishedAndOpenTests_whenLastAnsweredAt_thenIsTheLatestOfTheOwner() {
        // Given
        val latest = this.reviewedAt.plusSeconds(7200)
        practiceTest(lastAnsweredAt = this.reviewedAt.plusSeconds(60), endedAt = this.reviewedAt.plusSeconds(120))
        practiceTest(answered = 2, lastAnsweredAt = latest)
        practiceTest(ownerId = this.otherOwner, lastAnsweredAt = latest.plusSeconds(1))

        // When / Then
        assertThat(this.repository.lastAnsweredAt(this.owner)).isEqualTo(latest)
    }

    @Test
    fun givenNoAnswers_whenLastAnsweredAt_thenIsNull() {
        practiceTest()

        assertThat(this.repository.lastAnsweredAt(this.owner)).isNull()
    }

    @Test
    fun givenDeletedAndOtherOwnersEntries_whenFirstEntryAt_thenIsTheFirstLiveEntryOfTheOwner() {
        // Given
        val deleted = entry(createdAt = this.reviewedAt.minusSeconds(3600))
        entry(createdAt = this.reviewedAt.plusSeconds(60))
        entry(ownerId = this.otherOwner, createdAt = this.reviewedAt.minusSeconds(7200))
        this.transactionTemplate.executeWithoutResult {
            this.entryRepository.markDeleted(this.owner, deleted.id, this.reviewedAt)
        }

        // When / Then
        assertThat(this.repository.firstEntryAt(this.owner)).isEqualTo(this.reviewedAt.plusSeconds(60))
    }
}
