package com.proactivedevs.lessoner.application.practice

import com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest.AbandonPracticeTestCommand
import com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest.AbandonPracticeTestHandler
import com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion.AnswerPracticeQuestionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion.AnswerPracticeQuestionHandler
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartPracticeTestCommand
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartPracticeTestHandler
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest.GetPracticeTestHandler
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest.GetPracticeTestQuery
import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.Outcome
import com.proactivedevs.lessoner.domain.practice.PracticeCandidate
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.PracticeTestStatus
import com.proactivedevs.lessoner.domain.practice.QuestionDraft
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.practice.Step
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.random.Random

class PracticeHandlersTest {
    private val practiceRepository = mockk<PracticeRepository>(relaxUnitFun = true)
    private val metricsRepository = mockk<MetricsRepository>()
    private val tagRepository = mockk<TagRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val now = Instant.parse("2026-12-10T23:30:00Z")
    private val clock = Clock.fixed(this.now, ZoneOffset.UTC)
    private val madrid = ZoneId.of("Europe/Madrid")
    private val owner = Instancio.create(OwnerId::class.java)

    private val start =
        StartPracticeTestHandler(
            this.practiceRepository,
            this.metricsRepository,
            this.tagRepository,
            this.currentOwner,
            this.clock,
            Random(1),
        )
    private val answer = AnswerPracticeQuestionHandler(this.practiceRepository, this.currentOwner, this.clock)
    private val abandon = AbandonPracticeTestHandler(this.practiceRepository, this.currentOwner, this.clock)
    private val get = GetPracticeTestHandler(this.practiceRepository, this.currentOwner)

    @BeforeEach
    fun setUp() {
        every { currentOwner.get() } returns owner
    }

    private fun entry(tags: Set<com.proactivedevs.lessoner.domain.tag.TagId> = emptySet()) =
        Entry.register(
            this.owner,
            EntryText.of("I have gone home yesterday"),
            EntryText.of("I went home yesterday"),
            null,
            tags,
            null,
            this.now.minusSeconds(86_400),
        )

    private fun practiceTest(entry: Entry = entry()) =
        PracticeTest.prepare(
            this.owner,
            listOf(QuestionDraft(entry, ExerciseFactory.create(entry, emptyList(), GapMode.CHOICE, Random(1)))),
            this.now,
        )

    private fun assertFails(
        code: ErrorCode,
        block: () -> Unit,
    ) {
        assertThatThrownBy(block)
            .isInstanceOfSatisfying(FunctionalException::class.java) { assertThat(it.code).isEqualTo(code.code) }
    }

    @Test
    fun givenATestInProgress_whenStart_thenReturnsItWithoutPreparingAnother() {
        // Given
        val inProgress = practiceTest()
        every { practiceRepository.findTestInProgressForUpdate(owner) } returns inProgress

        // When
        val started = start.execute(StartPracticeTestCommand(madrid))

        // Then
        assertThat(started.test).isEqualTo(inProgress)
        assertThat(started.created).isFalse()
        verifyOrder {
            practiceRepository.lockOwner(owner)
            practiceRepository.findTestInProgressForUpdate(owner)
        }
        verify(exactly = 0) { practiceRepository.saveTest(any()) }
    }

    private fun givenNoTestAndCandidates(
        candidates: List<PracticeCandidate>,
        errors: TagErrorCounts = TagErrorCounts(emptyMap(), 0),
    ) {
        every { practiceRepository.findTestInProgressForUpdate(owner) } returns null
        // 23:30 UTC is already the 11th in Madrid, so today ends at its midnight
        every {
            practiceRepository.findDueCandidates(owner, Instant.parse("2026-12-11T23:00:00Z"))
        } returns candidates
        every {
            metricsRepository.countErrorsByTag(owner, now.minus(Duration.ofDays(30)), now)
        } returns errors
    }

    @Test
    fun givenNothingDue_whenStart_thenFailsWithoutSaving() {
        givenNoTestAndCandidates(emptyList())

        assertFails(ErrorCode.NOTHING_TO_PRACTICE) { start.execute(StartPracticeTestCommand(madrid)) }
        verify(exactly = 0) { practiceRepository.saveTest(any()) }
    }

    @Test
    fun givenMoreThanTwentyDue_whenStart_thenSavesAReviewOfTwentyWithTheGapModesOfTheirLevelsAndTags() {
        // Given
        val tag = Tag.create(owner, TagName.of("Tenses"), now)
        val tagged = entry(setOf(tag.id))
        val levelTwo =
            ReviewItem(tagged.id, owner, MemoryState.reviewed(ReviewLevel(2), false, now.minusSeconds(999_999)))
        val candidates = listOf(PracticeCandidate(tagged, levelTwo)) + List(25) { PracticeCandidate(entry(), null) }
        givenNoTestAndCandidates(candidates, TagErrorCounts(mapOf(tag.id to 3), 0))
        every { tagRepository.findAllByIds(owner, setOf(tag.id)) } returns listOf(tag)
        every { practiceRepository.findDistractorSources(owner, setOf(tag.id)) } returns emptyList()
        val saved = slot<PracticeTest>()
        every { practiceRepository.saveTest(capture(saved)) } just runs

        // When
        val started = start.execute(StartPracticeTestCommand(madrid))

        // Then
        assertThat(started.created).isTrue()
        assertThat(saved.captured).isEqualTo(started.test)
        assertThat(started.test.totalQuestions).isEqualTo(20)
        assertThat(started.test.questions.map { it.gapMode })
            .startsWith(GapMode.WRITE)
            .endsWith(GapMode.CHOICE)
    }

    private fun command(
        test: PracticeTest,
        response: String = "went",
    ) = AnswerPracticeQuestionCommand(
        test.id.value,
        test.questions
            .single()
            .id.value,
        Step.CHOOSE,
        listOf(response),
        Duration.ofSeconds(3),
    )

    private fun givenStored(
        test: PracticeTest,
        review: ReviewItem? = null,
    ) {
        every { practiceRepository.findTestForUpdate(owner, test.id) } returns test
        every { practiceRepository.findReviewItem(owner, test.questions.single().entryId!!) } returns review
    }

    @Test
    fun givenANewEntry_whenAnswer_thenSavesTheTestAndItsNewReviewState() {
        // Given
        val test = practiceTest()
        givenStored(test)
        val item = slot<ReviewItem>()
        every { practiceRepository.saveReviewItem(capture(item)) } just runs

        // When
        val result = answer.execute(command(test))

        // Then
        assertThat(result.outcome).isEqualTo(Outcome.CORRECT)
        assertThat(item.captured.entryId).isEqualTo(test.questions.single().entryId)
        assertThat(item.captured.memory.level).isEqualTo(ReviewLevel(2))
        verifyOrder {
            practiceRepository.lockOwner(owner)
            practiceRepository.findTestForUpdate(owner, test.id)
            practiceRepository.saveTest(result.test)
            practiceRepository.saveReviewItem(any())
        }
    }

    @Test
    fun givenAnAlreadyAnsweredQuestion_whenAnswerAgain_thenNothingIsSaved() {
        // Given
        val answered = practiceTest()
        val done =
            answered.answer(answered.questions.single().id, Step.CHOOSE, listOf("went"), Duration.ZERO, null, now).test
        givenStored(done)

        // When
        val result = answer.execute(command(done))

        // Then
        assertThat(result.outcome).isEqualTo(Outcome.CORRECT)
        verify(exactly = 0) { practiceRepository.saveTest(any()) }
        verify(exactly = 0) { practiceRepository.saveReviewItem(any()) }
    }

    @Test
    fun givenAWrongWriting_whenAnswer_thenSavesTheAttemptButNotTheReviewState() {
        // Given
        val entry = entry()
        val test =
            PracticeTest.prepare(
                owner,
                listOf(QuestionDraft(entry, ExerciseFactory.create(entry, emptyList(), GapMode.WRITE, Random(1)))),
                now,
            )
        assertThat(test.questions.single().exercise).isInstanceOf(Exercise.FillGap::class.java)
        givenStored(test)

        // When
        val result = answer.execute(command(test, "goed").copy(step = Step.WRITE))

        // Then
        assertThat(result.outcome).isEqualTo(Outcome.RETRY)
        verify { practiceRepository.saveTest(result.test) }
        verify(exactly = 0) { practiceRepository.saveReviewItem(any()) }
    }

    @Test
    fun givenNoTestOfTheOwner_whenAnswerAbandonOrGet_thenItIsNotFound() {
        every { practiceRepository.findTestForUpdate(owner, any()) } returns null
        every { practiceRepository.findTest(owner, any()) } returns null
        val id = UUID.randomUUID()

        assertFails(ErrorCode.PRACTICE_TEST_NOT_FOUND) {
            answer.execute(AnswerPracticeQuestionCommand(id, id, Step.CHOOSE, emptyList(), Duration.ZERO))
        }
        assertFails(ErrorCode.PRACTICE_TEST_NOT_FOUND) { abandon.execute(AbandonPracticeTestCommand(id)) }
        assertFails(ErrorCode.PRACTICE_TEST_NOT_FOUND) { get.execute(GetPracticeTestQuery(id)) }
    }

    @Test
    fun givenATestInProgress_whenAbandon_thenSavesItAbandonedOnlyOnce() {
        // Given
        val test = practiceTest()
        every { practiceRepository.findTestForUpdate(owner, test.id) } returns test

        // When
        val abandoned = abandon.execute(AbandonPracticeTestCommand(test.id.value))
        every { practiceRepository.findTestForUpdate(owner, test.id) } returns abandoned
        abandon.execute(AbandonPracticeTestCommand(test.id.value))

        // Then
        assertThat(abandoned.status).isEqualTo(PracticeTestStatus.ABANDONED)
        verify(exactly = 1) { practiceRepository.saveTest(abandoned) }
    }

    @Test
    fun givenAStoredTest_whenGet_thenReturnsIt() {
        val test = practiceTest()
        every { practiceRepository.findTest(owner, test.id) } returns test

        assertThat(get.execute(GetPracticeTestQuery(test.id.value))).isEqualTo(test)
    }

    private val invalidation = PracticeInvalidation(this.practiceRepository, this.clock)

    @Test
    fun givenATestWithTheEntry_whenForget_thenSkipsItAndDeletesTheReviewState() {
        // Given
        val first = entry()
        val second = entry()
        val test =
            PracticeTest.prepare(
                owner,
                listOf(first, second).map {
                    QuestionDraft(it, ExerciseFactory.create(it, emptyList(), GapMode.CHOICE, Random(1)))
                },
                now,
            )
        every { practiceRepository.findTestInProgressForUpdate(owner) } returns test

        // When
        invalidation.forget(owner, first.id)

        // Then
        verifyOrder {
            practiceRepository.saveTest(test.skip(first.id, now))
            practiceRepository.deleteReviewItem(owner, first.id)
        }
    }

    @Test
    fun givenTheOnlyQuestion_whenSkip_thenTheTestIsDeleted() {
        val entry = entry()
        val test = practiceTest(entry)
        every { practiceRepository.findTestInProgressForUpdate(owner) } returns test

        invalidation.skip(owner, entry.id)

        verify { practiceRepository.deleteTest(test.id) }
        verify(exactly = 0) { practiceRepository.saveTest(any()) }
        verify(exactly = 0) { practiceRepository.deleteReviewItem(any(), any()) }
    }

    @Test
    fun givenNoTestOrAnotherEntry_whenSkip_thenNothingIsWritten() {
        every { practiceRepository.findTestInProgressForUpdate(owner) } returns null
        invalidation.skip(owner, entry().id)
        every { practiceRepository.findTestInProgressForUpdate(owner) } returns practiceTest()
        invalidation.skip(owner, entry().id)

        verify(exactly = 0) { practiceRepository.saveTest(any()) }
        verify(exactly = 0) { practiceRepository.deleteTest(any()) }
    }
}
