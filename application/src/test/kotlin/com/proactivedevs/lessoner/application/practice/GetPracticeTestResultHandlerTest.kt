package com.proactivedevs.lessoner.application.practice

import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult.GetPracticeTestResultHandler
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult.GetPracticeTestResultQuery
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.QuestionDraft
import com.proactivedevs.lessoner.domain.practice.Step
import com.proactivedevs.lessoner.domain.practice.exercise.Exercise
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.random.Random

class GetPracticeTestResultHandlerTest {
    private val practiceRepository = mockk<PracticeRepository>()
    private val entryRepository = mockk<EntryRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val owner = Instancio.create(OwnerId::class.java)
    private val now = Instant.parse("2026-12-10T17:00:00Z")

    private val handler =
        GetPracticeTestResultHandler(this.practiceRepository, this.entryRepository, this.currentOwner)

    init {
        every { currentOwner.get() } returns owner
    }

    private fun entry(): Entry =
        Entry.register(
            this.owner,
            EntryText.of("Yesterday I have gone home."),
            EntryText.of("Yesterday I went home."),
            null,
            emptySet(),
            null,
            this.now,
            type = EntryType.ERROR,
        )

    private fun abandonedAfterAnswering(vararg entries: Entry): PracticeTest {
        var test =
            PracticeTest.prepare(
                this.owner,
                entries.map { QuestionDraft(it, ExerciseFactory.create(it, emptyList(), GapMode.CHOICE, Random(1))) },
                this.now,
            )
        test.questions.forEach {
            val gaps = (it.exercise as Exercise.FillGap).gaps.map { gap -> gap.answer }
            test = test.answer(it.id, Step.CHOOSE, gaps, Duration.ofSeconds(1), null, this.now).test
        }
        return test
    }

    @Test
    fun givenAFinishedReview_whenResult_thenItSaysWhichEntriesStillExist() {
        val kept = entry()
        val deleted = entry()
        val test = abandonedAfterAnswering(kept, deleted)
        every { practiceRepository.findTest(owner, test.id) } returns test
        every { entryRepository.findExistingIds(owner, listOf(kept.id, deleted.id)) } returns setOf(kept.id)

        val detail = this.handler.execute(GetPracticeTestResultQuery(test.id.value))

        assertThat(detail.result).isEqualTo(test.result())
        assertThat(detail.existingEntries).containsExactly(kept.id)
        verify { entryRepository.findExistingIds(owner, listOf(kept.id, deleted.id)) }
    }

    @Test
    fun givenNoReviewOfTheOwner_whenResult_thenItFails() {
        every { practiceRepository.findTest(owner, any()) } returns null

        assertThatThrownBy { this.handler.execute(Instancio.create(GetPracticeTestResultQuery::class.java)) }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.PRACTICE_TEST_NOT_FOUND.code)
            }
    }
}
