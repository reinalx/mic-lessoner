package com.proactivedevs.lessoner.domain.practice.exercise

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.practice.PracticeFixtures.entry
import com.proactivedevs.lessoner.domain.tag.TagId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.util.UUID
import kotlin.random.Random

class ExerciseFactoryTest {
    private val tenses = TagId(UUID.randomUUID())

    private fun create(
        entry: Entry,
        sources: List<Entry> = emptyList(),
        mode: GapMode = GapMode.CHOICE,
    ): Exercise = ExerciseFactory.create(entry, sources, mode, Random(7))

    private fun gaps(exercise: Exercise): List<Gap> = (exercise as Exercise.FillGap).gaps

    @Test
    fun givenOneChangedPart_whenCreate_thenItIsAGapInTheCorrectedSentence() {
        val exercise = create(entry()) as Exercise.FillGap

        assertThat(exercise.parts).containsExactly("Yesterday I ", " to the supermarket.")
        assertThat(exercise.gaps.map { it.answer }).containsExactly("went")
    }

    @Test
    fun givenTwoChangedParts_whenCreate_thenThereAreTwoGaps() {
        val exercise =
            create(entry("I am living here from 2019.", "I have been living here since 2019.")) as Exercise.FillGap

        assertThat(exercise.parts).containsExactly("I ", " living here ", " 2019.")
        assertThat(exercise.gaps.map { it.answer }).containsExactly("have been", "since")
    }

    @Test
    fun givenAGapAtBothEnds_whenCreate_thenTheOuterPartsAreEmpty() {
        val exercise = create(entry("Much people came to the big", "Many people came to the party")) as Exercise.FillGap

        assertThat(exercise.parts).containsExactly("", " people came to the ", "")
    }

    @ParameterizedTest
    @CsvSource(
        "I am agree with you.,I agree with you.",
        "He go to a school in the bus,He goes to the school by bus",
        "It was raining cats and dogs.,It poured.",
        "i think so,I think so.",
    )
    fun givenWhatDoesNotFitAGap_whenCreate_thenBothSentencesAreOffered(
        original: String,
        corrected: String,
    ) {
        val exercise = create(entry(original, corrected)) as Exercise.ChooseCorrect

        assertThat(exercise.sentences).containsExactlyInAnyOrder(original, corrected)
        assertThat(exercise.sentences[exercise.correctIndex]).isEqualTo(corrected)
    }

    @Test
    fun givenAnotherEntryWithATagInCommon_whenCreate_thenItsMistakeIsAnOption() {
        val asked = entry(tags = setOf(tenses))
        val other = entry("She did go home.", "She went home.", tags = setOf(tenses))
        val unrelated = entry("He goed home.", "He went home.", tags = setOf(TagId(UUID.randomUUID())))

        val gap = gaps(create(asked, listOf(asked, unrelated, other))).single()

        assertThat(gap.options).containsExactlyInAnyOrder("went", "have gone", "did go")
        assertThat(gap.said).isEqualTo("have gone")
    }

    @Test
    fun givenNoEntryWithATagInCommon_whenCreate_thenThereAreTwoOptions() {
        val gap = gaps(create(entry(tags = setOf(tenses)))).single()

        assertThat(gap.options).containsExactlyInAnyOrder("went", "have gone")
    }

    @Test
    fun givenAMissingWord_whenCreate_thenNothingIsAnOption() {
        val gap = gaps(create(entry("I listen music.", "I listen to music."))).single()

        assertThat(gap.options).containsExactlyInAnyOrder("to", "")
    }

    @Test
    fun givenADistractorEqualToAnOption_whenCreate_thenItIsNotRepeated() {
        val asked = entry(tags = setOf(tenses))
        val same = entry("I Have Gone home.", "I went home.", tags = setOf(tenses))

        assertThat(gaps(create(asked, listOf(same))).single().options).hasSize(2)
    }

    @Test
    fun givenTwoGapsAndTwoDistractors_whenCreate_thenEachGapGetsItsOwn() {
        val asked = entry("I am living here from 2019.", "I have been living here since 2019.", setOf(tenses))
        val sources =
            listOf(
                entry("I did go.", "I went.", tags = setOf(tenses)),
                entry("I stay at home.", "I stayed at home.", tags = setOf(tenses)),
            )

        val gaps = gaps(create(asked, sources))

        assertThat(gaps.map { it.options.size }).containsExactly(3, 3)
        assertThat(gaps.flatMap { it.options }.filter { it in setOf("did go", "stay") })
            .containsExactlyInAnyOrder("did go", "stay")
    }

    @Test
    fun givenAMode_whenCreate_thenTheGapsKeepIt() {
        assertThat((create(entry(), mode = GapMode.WRITE) as Exercise.FillGap).mode).isEqualTo(GapMode.WRITE)
    }
}
