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
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.QuestionDraft
import com.proactivedevs.lessoner.domain.practice.QuestionState
import com.proactivedevs.lessoner.domain.practice.ReviewCounts
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.practice.Step
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import com.proactivedevs.lessoner.domain.tag.TagId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.random.Random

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
            "insert into lessoner.review_item " +
                "(entry_id, owner_id, level, mastered, reviewed_at, due_at, mastered_at) " +
                "values (?, ?, 5, ?, ?, ?, ?)",
            entry.id.value,
            entry.ownerId.value,
            mastered,
            Timestamp.from(this.reviewedAt),
            Timestamp.from(dueAt),
            Timestamp.from(this.reviewedAt).takeIf { mastered },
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
                    "(id, owner_id, started_at, questions, answered, last_answered_at, ended_at, outcome) " +
                    "values (?, ?, ?, 20, ?, ?, ?, ?)",
                it,
                ownerId.value,
                Timestamp.from(this.reviewedAt),
                answered,
                lastAnsweredAt?.let(Timestamp::from),
                endedAt?.let(Timestamp::from),
                endedAt?.let { _ -> "COMPLETED" },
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

    private fun tagged(
        entry: Entry,
        tagId: TagId,
    ) {
        this.jdbcTemplate.update(
            "insert into lessoner.entry_tag (entry_id, tag_id) values (?, ?)",
            entry.id.value,
            tagId.value,
        )
    }

    private fun tag(): TagId =
        TagId.new().also {
            this.jdbcTemplate.update(
                "insert into lessoner.tag (id, owner_id, name, created_at) values (?, ?, ?, now())",
                it.value,
                this.owner.value,
                "tag-${it.value}",
            )
        }

    private fun delete(entry: Entry) {
        this.transactionTemplate.executeWithoutResult {
            this.entryRepository.markDeleted(this.owner, entry.id, this.reviewedAt)
        }
    }

    private fun newTest(vararg entries: Entry) =
        PracticeTest.prepare(
            this.owner,
            entries.map { QuestionDraft(it, ExerciseFactory.create(it, emptyList(), GapMode.CHOICE, Random(1))) },
            this.reviewedAt,
        )

    @Suppress("UNCHECKED_CAST")
    private fun <T> inTransaction(block: () -> T): T = this.transactionTemplate.execute { block() } as T

    @Test
    fun givenNewDueLaterDeletedAndOthersEntries_whenFindDueCandidates_thenOnlyTheDueLiveOnesWithTheirTags() {
        // Given
        val tags = setOf(tag(), tag())
        val new = entry().also { entry -> tags.forEach { tagged(entry, it) } }
        val due = entry().also { practiced(it, dueAt = this.endOfToday.minusSeconds(1)) }
        entry().also { practiced(it, dueAt = this.endOfToday) }
        entry().also { delete(it) }
        entry(ownerId = this.otherOwner)

        // When
        val candidates = inTransaction { this.repository.findDueCandidates(this.owner, this.endOfToday) }

        // Then
        assertThat(candidates.map { it.entry.id }).containsExactlyInAnyOrder(new.id, due.id)
        assertThat(candidates.single { it.entry.id == new.id }.entry.tagIds).isEqualTo(tags)
        assertThat(candidates.single { it.entry.id == new.id }.review).isNull()
        assertThat(
            candidates
                .single { it.entry.id == due.id }
                .review
                ?.memory
                ?.level,
        ).isEqualTo(ReviewLevel.LAST)
    }

    @Test
    fun givenTaggedEntries_whenFindDistractorSources_thenTheLiveOnesOfTheOwnerWithAnyOfTheTags() {
        val wanted = tag()
        val second = tag()
        val both =
            entry().also {
                tagged(it, wanted)
                tagged(it, second)
            }
        val one = entry().also { tagged(it, second) }
        entry().also { tagged(it, tag()) }
        entry().also {
            tagged(it, wanted)
            delete(it)
        }
        entry(ownerId = this.otherOwner).also { tagged(it, wanted) }

        val sources = inTransaction { this.repository.findDistractorSources(this.owner, setOf(wanted, second)) }

        assertThat(sources.map { it.id }).containsExactlyInAnyOrder(both.id, one.id)
        assertThat(sources.single { it.id == both.id }.tagIds).containsExactlyInAnyOrder(wanted, second)
        assertThat(this.repository.findDistractorSources(this.owner, emptySet())).isEmpty()
    }

    @Test
    fun givenASavedTest_whenAnsweredAndSavedAgain_thenItIsReadWithItsQuestionsInOrder() {
        // Given
        val test = newTest(entry(), entry())
        inTransaction { this.repository.saveTest(test) }
        val answered =
            test.answer(test.questions[0].id, Step.CHOOSE, listOf("am", "old"), Duration.ZERO, null, reviewedAt)

        // When
        inTransaction { this.repository.saveTest(answered.test) }

        // Then
        assertThat(inTransaction { this.repository.findTest(this.owner, test.id) }).isEqualTo(answered.test)
        assertThat(inTransaction { this.repository.findTestForUpdate(this.owner, test.id) }).isEqualTo(answered.test)
        assertThat(inTransaction { this.repository.findTestInProgressForUpdate(this.owner) }).isEqualTo(answered.test)
        assertThat(this.repository.findTestInProgress(this.owner)).isEqualTo(PracticeTestProgress(test.id, 1, 2))
        assertThat(this.repository.lastAnsweredAt(this.owner)).isEqualTo(this.reviewedAt)
    }

    @Test
    fun givenAnotherOwnersTestAndReviewState_whenRead_thenNothingIsReturned() {
        val entry = entry().also { practiced(it, dueAt = this.endOfToday) }
        val test = newTest(entry)
        inTransaction { this.repository.saveTest(test) }

        assertThat(inTransaction { this.repository.findTest(this.otherOwner, test.id) }).isNull()
        assertThat(inTransaction { this.repository.findTestForUpdate(this.otherOwner, test.id) }).isNull()
        assertThat(inTransaction { this.repository.findTestInProgressForUpdate(this.otherOwner) }).isNull()
        assertThat(this.repository.findReviewItem(this.otherOwner, entry.id)).isNull()
        inTransaction { this.repository.deleteReviewItem(this.otherOwner, entry.id) }
        assertThat(this.repository.findReviewItem(this.owner, entry.id)).isNotNull()
    }

    @Test
    fun givenAReviewState_whenSavedAgainAndDeleted_thenItIsUpdatedAndGone() {
        val entry = entry()
        val item = ReviewItem(entry.id, this.owner, MemoryState.reviewed(ReviewLevel(2), false, this.reviewedAt))
        inTransaction { this.repository.saveReviewItem(item) }
        val updated = item.copy(memory = item.memory.copy(lapses = 1, writingFailureStreak = 2, recoveryHits = 1))

        inTransaction { this.repository.saveReviewItem(updated) }

        assertThat(this.repository.findReviewItem(this.owner, entry.id)).isEqualTo(updated)
        inTransaction { this.repository.deleteReviewItem(this.owner, entry.id) }
        assertThat(this.repository.findReviewItem(this.owner, entry.id)).isNull()
    }

    @Test
    fun givenATest_whenItsEntryIsPurgedOrItIsDeleted_thenTheCopyStaysAndThenTheQuestionsGo() {
        val entry = entry()
        val test = newTest(entry)
        inTransaction { this.repository.saveTest(test) }

        this.jdbcTemplate.update("delete from lessoner.entry where id = ?", entry.id.value)

        val question = inTransaction { this.repository.findTest(this.owner, test.id) }!!.questions.single()
        assertThat(question.entryId).isNull()
        assertThat(question.snapshot).isEqualTo(test.questions.single().snapshot)

        inTransaction { this.repository.deleteTest(test.id) }

        assertThat(
            this.jdbcTemplate.queryForObject("select count(*) from lessoner.practice_question", Int::class.java),
        ).isZero()
    }

    @Test
    fun givenTheSolutionWasAskedFor_whenSavedAndRead_thenWhatWasWrittenIsKept() {
        val entry = entry()
        val test =
            PracticeTest.prepare(
                this.owner,
                listOf(QuestionDraft(entry, ExerciseFactory.create(entry, emptyList(), GapMode.WRITE, Random(1)))),
                this.reviewedAt,
            )
        inTransaction { this.repository.saveTest(test) }
        val question = test.questions.single()
        val attempt = List((question.exercise as Exercise.FillGap).gaps.size) { "goed" }
        val failed = test.answer(question.id, Step.WRITE, attempt, Duration.ZERO, null, reviewedAt)
        inTransaction { this.repository.saveTest(failed.test) }
        val solved = failed.test.answer(question.id, Step.SOLUTION, emptyList(), Duration.ZERO, null, reviewedAt)

        inTransaction { this.repository.saveTest(solved.test) }

        val saved = inTransaction { this.repository.findTest(this.owner, test.id) }!!.questions.single()
        assertThat(saved.state).isEqualTo(QuestionState.ANSWERED)
        assertThat(saved.writtenAttempt).isEqualTo(attempt)
    }

    @Test
    fun givenDeletedAndOtherOwnersEntries_whenFindExistingIds_thenOnlyTheLiveOnesOfTheOwner() {
        val live = entry()
        val deleted = entry().also { delete(it) }
        val others = entry(ownerId = this.otherOwner)

        assertThat(this.entryRepository.findExistingIds(this.owner, listOf(live.id, deleted.id, others.id)))
            .containsExactly(live.id)
        assertThat(this.entryRepository.findExistingIds(this.owner, emptyList())).isEmpty()
    }

    private fun assertWaitsFor(
        holder: () -> Unit,
        waiter: () -> Unit,
    ) {
        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val first =
                executor.submit {
                    inTransaction {
                        holder()
                        held.countDown()
                        release.await()
                    }
                }
            held.await()
            val second = executor.submit { inTransaction { waiter() } }
            assertThatThrownBy { second.get(500, TimeUnit.MILLISECONDS) }.isInstanceOf(TimeoutException::class.java)
            release.countDown()
            first.get(10, TimeUnit.SECONDS)
            second.get(10, TimeUnit.SECONDS)
        } finally {
            release.countDown()
            executor.shutdown()
        }
    }

    @Test
    fun givenALockedOwnerOrTest_whenAnotherTransactionAsksForIt_thenItWaits() {
        val test = newTest(entry())
        inTransaction { this.repository.saveTest(test) }

        assertWaitsFor(
            { this.repository.lockOwner(this.owner) },
            { this.repository.lockOwner(this.owner) },
        )
        assertWaitsFor(
            { this.repository.findTestForUpdate(this.owner, test.id) },
            { this.repository.findTestForUpdate(this.owner, test.id) },
        )
    }

    @Test
    fun givenPastTests_thenOnlyTheFinishedOnesOfTheOwnerWithAnswersAreCounted() {
        practiceTest()
        val ended = this.reviewedAt.plusSeconds(60)
        practiceTest(answered = 0, endedAt = ended)
        practiceTest(ownerId = this.otherOwner, answered = 1, endedAt = ended)

        assertThat(this.repository.countPastTests(this.owner).total).isZero()
        assertThat(this.repository.findPastTests(this.owner, 0, 20).items).isEmpty()
    }

    private fun question(
        testId: UUID,
        position: Int,
        grade: String?,
        state: String = if (grade == null) "SKIPPED" else "ANSWERED",
    ) {
        this.jdbcTemplate.update(
            "insert into lessoner.practice_question (id, test_id, position, entry_type, original_text, " +
                "corrected_text, exercise, state, grade, elapsed_ms, answered_at) " +
                "values (?, ?, ?, 'ERROR', 'a', 'b', '{}'::jsonb, ?, ?, 1000, ?)",
            UUID.randomUUID(),
            testId,
            position,
            state,
            grade,
            grade?.let { Timestamp.from(this.reviewedAt) },
        )
    }

    @Test
    fun givenTwoReviewsEndedAtTheSameInstant_thenThePagesNeitherRepeatNorMissThem() {
        val ended = this.reviewedAt.plusSeconds(60)
        val ids =
            (1..2).map {
                practiceTest(answered = 2, endedAt = ended).also { test ->
                    question(test, 1, "CORRECT")
                    question(test, 2, "WRONG")
                    question(test, 3, null)
                }
            }

        val pages = (0..1).flatMap { this.repository.findPastTests(this.owner, it, 1).items }

        assertThat(pages.map { it.id.value }).containsExactlyInAnyOrderElementsOf(ids)
        assertThat(pages.map { listOf(it.questions, it.answered, it.wrong) }).containsOnly(listOf(2, 2, 1))
        assertThat(pages.map { it.elapsed }).containsOnly(Duration.ofSeconds(2))
    }

    @Test
    fun givenEntriesInEveryState_thenTheLevelsAndListsSplitThem() {
        fun state(
            entry: Entry,
            level: Int,
            lapses: Int,
        ) = this.jdbcTemplate.update(
            "insert into lessoner.review_item (entry_id, owner_id, level, mastered, reviewed_at, due_at, lapses) " +
                "values (?, ?, ?, false, ?, ?, ?)",
            entry.id.value,
            entry.ownerId.value,
            level,
            Timestamp.from(this.reviewedAt),
            Timestamp.from(this.endOfToday),
            lapses,
        )
        entry()
        val tied = listOf(entry(), entry()).onEach { state(it, 3, 2) }
        state(entry(), 4, 8)
        state(entry(), 1, 1)
        state(entry(this.otherOwner), 1, 9)
        val deleted = entry().also { state(it, 1, 5) }
        this.jdbcTemplate.update("update lessoner.entry set deleted_at = now() where id = ?", deleted.id.value)

        val struggling = this.repository.findStrugglingEntries(this.owner, 0, 20)
        val counts = this.repository.countByLevel(this.owner)

        assertThat(struggling.items.map { it.entryId.value.toString() })
            .containsExactlyElementsOf(tied.map { it.id.value.toString() }.sorted())
        assertThat(struggling.totalElements).isEqualTo(2)
        assertThat(counts.newEntries + counts.levels.values.sum() + counts.masteredEntries).isEqualTo(5)
    }
}
