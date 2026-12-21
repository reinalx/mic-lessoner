package com.proactivedevs.lessoner.domain.practice

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.metrics.TagErrorCounts
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.NOW
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.OWNER
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.entry
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId

class PracticeSelectionTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = NOW.atZone(zone).toLocalDate()
    private val noErrors = TagErrorCounts(emptyMap(), 0)

    private fun practiced(
        daysLate: Long,
        lapses: Int = 0,
        entry: Entry = entry(),
        dueAt: Instant = NOW.minusSeconds(daysLate * 86_400),
    ) = PracticeCandidate(
        entry,
        ReviewItem(
            entry.id,
            OWNER,
            MemoryState(ReviewLevel.FIRST, false, dueAt.minusSeconds(86_400), dueAt, lapses = lapses),
        ),
    )

    private fun new(entry: Entry = entry()) = PracticeCandidate(entry, null)

    private fun select(
        candidates: List<PracticeCandidate>,
        errors: TagErrorCounts = noErrors,
    ) = PracticeSelection.of(candidates, errors, today, zone)

    @Test
    fun givenLateTodayAndNew_whenOf_thenTheLongestWaitingComesFirst() {
        val late = practiced(daysLate = 3)
        val due = practiced(daysLate = 0)
        val never = new()

        assertThat(select(listOf(never, due, late))).containsExactly(late, due, never)
    }

    @Test
    fun givenTheSameWait_whenOf_thenTheMostFailedComesFirstAndThenTheOneDueEarlier() {
        val once = practiced(daysLate = 2, lapses = 1)
        val oftenLater = practiced(daysLate = 2, lapses = 4, dueAt = NOW.minusSeconds(2 * 86_400))
        val oftenEarlier = practiced(daysLate = 2, lapses = 4, dueAt = NOW.minusSeconds(2 * 86_400 + 60))

        assertThat(select(listOf(once, oftenLater, oftenEarlier))).containsExactly(oftenEarlier, oftenLater, once)
    }

    @Test
    fun givenNewEntries_whenOf_thenTheirTagsWithMoreErrorsComeFirstAndThenTheOldest() {
        val tenses = TagId.new()
        val prepositions = TagId.new()
        val untagged = new(entry(createdAt = NOW.minusSeconds(900_000)))
        val preposition = new(entry(tags = setOf(prepositions), createdAt = NOW.minusSeconds(800_000)))
        val olderTense = new(entry(tags = setOf(tenses), createdAt = NOW.minusSeconds(700_000)))
        val newerTense = new(entry(tags = setOf(tenses, prepositions), createdAt = NOW.minusSeconds(600_000)))
        val errors = TagErrorCounts(mapOf(tenses to 9, prepositions to 2), 0)

        assertThat(select(listOf(untagged, preposition, newerTense, olderTense), errors))
            .containsExactly(olderTense, newerTense, preposition, untagged)
    }

    @Test
    fun givenMoreThanTwenty_whenOf_thenThePracticedFillTheReview() {
        val practiced = List(22) { practiced(daysLate = 1) }
        val selected = select(practiced + List(5) { new() })

        assertThat(selected).hasSize(20)
        assertThat(selected).allMatch { it.review != null }
    }

    @Test
    fun givenIdenticalSentences_whenOf_thenTheyAreLeftOut() {
        assertThat(select(listOf(new(entry("Same.", "Same."))))).isEmpty()
    }

    @Test
    fun givenErrorsByTag_whenTop_thenTheThreeLiveTagsWithMoreErrorsAndByNameOnTies() {
        fun tag(name: String) = Tag.create(OWNER, TagName.of(name), NOW)
        val verbs = tag("Verbs")
        val articles = tag("Articles")
        val nouns = tag("Nouns")
        val words = tag("Words")
        val deleted = tag("Old").delete(NOW)
        val unused = tag("Unused")
        val errors =
            TagErrorCounts(mapOf(verbs.id to 9, articles.id to 2, nouns.id to 2, words.id to 2, deleted.id to 20), 0)

        assertThat(TopErrorTags.of(errors, listOf(words, nouns, articles, verbs, deleted, unused)))
            .containsExactlyInAnyOrder(verbs.id, articles.id, nouns.id)
    }
}
