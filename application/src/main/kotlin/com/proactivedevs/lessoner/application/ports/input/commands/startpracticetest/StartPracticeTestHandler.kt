package com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest

import com.proactivedevs.lessoner.application.ports.output.metrics.MetricsRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.PracticeCandidate
import com.proactivedevs.lessoner.domain.practice.PracticeSelection
import com.proactivedevs.lessoner.domain.practice.PracticeTest
import com.proactivedevs.lessoner.domain.practice.QuestionDraft
import com.proactivedevs.lessoner.domain.practice.TopErrorTags
import com.proactivedevs.lessoner.domain.practice.exercise.ExerciseFactory
import com.proactivedevs.lessoner.domain.practice.exercise.GapMode
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

@Service
class StartPracticeTestHandler(
    private val practiceRepository: PracticeRepository,
    private val metricsRepository: MetricsRepository,
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
    private val random: Random,
) : StartPracticeTestUseCase {
    @Transactional
    override fun execute(command: StartPracticeTestCommand): StartedPracticeTest {
        val ownerId = this.currentOwner.get()
        this.practiceRepository.lockOwner(ownerId)
        this.practiceRepository.findTestInProgressForUpdate(ownerId)?.let { return StartedPracticeTest(it, false) }
        val test = prepare(ownerId, command.zone)
        this.practiceRepository.saveTest(test)
        return StartedPracticeTest(test, true)
    }

    private fun prepare(
        ownerId: OwnerId,
        zone: ZoneId,
    ): PracticeTest {
        val now = this.clock.instant()
        val today = LocalDate.now(this.clock.withZone(zone))
        val candidates = this.practiceRepository.findDueCandidates(ownerId, endOf(today, zone))
        val tagErrors = this.metricsRepository.countErrorsByTag(ownerId, now - TOP_TAGS_WINDOW, now)
        val selected = PracticeSelection.of(candidates, tagErrors, today, zone)
        if (selected.isEmpty()) throw FunctionalException(ErrorCode.NOTHING_TO_PRACTICE)
        return PracticeTest.prepare(ownerId, draftsOf(ownerId, selected, tagErrors), now)
    }

    private fun draftsOf(
        ownerId: OwnerId,
        selected: List<PracticeCandidate>,
        tagErrors: TagErrorCounts,
    ): List<QuestionDraft> {
        val topTags = TopErrorTags.of(tagErrors, this.tagRepository.findAllByIds(ownerId, tagErrors.byTag.keys))
        val tagIds = selected.flatMapTo(mutableSetOf()) { it.entry.tagIds }
        val sources = this.practiceRepository.findDistractorSources(ownerId, tagIds)
        return selected.map { (entry, review) ->
            val mode = GapMode.of(review?.memory, entry.tagIds.any(topTags::contains))
            QuestionDraft(entry, ExerciseFactory.create(entry, sources, mode, this.random))
        }
    }

    private fun endOf(
        today: LocalDate,
        zone: ZoneId,
    ): Instant = today.plusDays(1).atStartOfDay(zone).toInstant()

    private companion object {
        val TOP_TAGS_WINDOW: Duration = Duration.ofDays(30)
    }
}
