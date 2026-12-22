package com.proactivedevs.lessoner.domain.practice.exercise

import com.proactivedevs.lessoner.domain.entry.Entry
import kotlin.random.Random

object ExerciseFactory {
    private const val MAX_GAPS = 2

    fun create(
        entry: Entry,
        distractorSources: List<Entry>,
        mode: GapMode,
        random: Random,
    ): Exercise {
        val diff = SentenceDiff.of(entry.originalText.value, entry.correctedText.value)
        return if (diff.fitsGaps()) {
            fillGap(entry, diff, distractorSources, mode, random)
        } else {
            chooseCorrect(entry, random)
        }
    }

    private fun SentenceDiff.fitsGaps(): Boolean =
        this.parts.size in 1..MAX_GAPS &&
            this.parts.all { it.addedWords > 0 } &&
            this.parts.sumOf { it.removedWords } * 2 <= this.originalWords &&
            this.parts.sumOf { it.addedWords } * 2 <= this.correctedWords

    private fun chooseCorrect(
        entry: Entry,
        random: Random,
    ): Exercise.ChooseCorrect {
        val sentences = listOf(entry.originalText.value, entry.correctedText.value).shuffled(random)
        return Exercise.ChooseCorrect(sentences, sentences.indexOf(entry.correctedText.value))
    }

    private fun fillGap(
        entry: Entry,
        diff: SentenceDiff,
        distractorSources: List<Entry>,
        mode: GapMode,
        random: Random,
    ): Exercise.FillGap {
        val corrected = entry.correctedText.value
        val ranges = diff.parts.mapNotNull { it.addedRange }
        val parts =
            (listOf(0) + ranges.map { it.end }).zip(ranges.map { it.start } + corrected.length) { from, to ->
                corrected.substring(from, to)
            }
        val fragments = fragmentsOf(entry, distractorSources).shuffled(random)
        val used = HashSet<String>()
        val gaps =
            diff.parts.map { part ->
                val own = setOf(normalizedWord(part.added), normalizedWord(part.removed))
                val candidates = fragments.filterNot { normalizedWord(it) in own }
                val distractor = candidates.firstOrNull { normalizedWord(it) !in used } ?: candidates.firstOrNull()
                distractor?.let { used += normalizedWord(it) }
                Gap(
                    answer = part.added,
                    said = part.removed,
                    options = listOfNotNull(part.added, part.removed, distractor).shuffled(random),
                )
            }
        return Exercise.FillGap(parts, gaps, mode)
    }

    private fun fragmentsOf(
        entry: Entry,
        sources: List<Entry>,
    ): List<String> =
        sources
            .filter { it.id != entry.id && it.tagIds.any(entry.tagIds::contains) }
            .mapNotNull { source ->
                SentenceDiff
                    .of(source.originalText.value, source.correctedText.value)
                    .parts
                    .firstOrNull { it.removedWords > 0 }
                    ?.removed
            }.distinctBy(::normalizedWord)
}
