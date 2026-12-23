package com.proactivedevs.lessoner.practice

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors

@IntegrationTest
class PracticeTestIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var entryRepository: EntryRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var client: AuthClient
    private lateinit var session: Cookie

    private val owner = OwnerId(UUID.fromString(TestAuth.OWNER_ID))
    private val otherOwner = OwnerId(UUID.randomUUID())
    private val zone = ZoneId.of("Europe/Madrid")
    private val now = Instant.now().truncatedTo(ChronoUnit.MICROS)

    private val gapSentences =
        "Yesterday I have gone to the supermarket." to "Yesterday I went to the supermarket."
    private val chooseSentences = "I am agree with you." to "I agree with you."

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.practice_test")
        this.jdbcTemplate.update("delete from lessoner.entry")
        this.jdbcTemplate.update("delete from lessoner.tag")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun entry(
        sentences: Pair<String, String> = this.gapSentences,
        tags: Set<TagId> = emptySet(),
        daysAgo: Long = 10,
        type: EntryType = EntryType.ERROR,
        ownerId: OwnerId = this.owner,
    ): Entry =
        Entry
            .register(
                ownerId,
                EntryText.of(sentences.first),
                EntryText.of(sentences.second),
                Explanation.of("Past simple with yesterday"),
                tags,
                null,
                this.now.minus(Duration.ofDays(daysAgo)),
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

    private fun tag(
        name: String,
        ownerId: OwnerId = this.owner,
    ): TagId =
        TagId.new().also {
            this.jdbcTemplate.update(
                "insert into lessoner.tag (id, owner_id, name, created_at) values (?, ?, ?, now())",
                it.value,
                ownerId.value,
                name,
            )
        }

    private fun reviewed(
        entry: Entry,
        level: Int,
        daysLate: Long = 0,
        mastered: Boolean = false,
        lapses: Int = 0,
    ) {
        val dueAt = this.now.minus(Duration.ofDays(daysLate)).minusSeconds(1)
        this.jdbcTemplate.update(
            "insert into lessoner.review_item " +
                "(entry_id, owner_id, level, mastered, reviewed_at, due_at, lapses, mastered_at) " +
                "values (?, ?, ?, ?, ?, ?, ?, ?)",
            entry.id.value,
            entry.ownerId.value,
            level,
            mastered,
            Timestamp.from(dueAt.minus(Duration.ofDays(1))),
            Timestamp.from(dueAt),
            lapses,
            Timestamp.from(dueAt.minus(Duration.ofDays(1))).takeIf { mastered },
        )
    }

    private fun makeDue(entry: Entry) {
        this.jdbcTemplate.update(
            "update lessoner.review_item set reviewed_at = ?, due_at = ? where entry_id = ?",
            Timestamp.from(this.now.minus(Duration.ofDays(2))),
            Timestamp.from(this.now.minus(Duration.ofDays(1))),
            entry.id.value,
        )
    }

    private fun review(entry: Entry): Map<String, Any?> =
        this.jdbcTemplate.queryForMap("select * from lessoner.review_item where entry_id = ?", entry.id.value)

    private fun daysUntilDue(entry: Entry): Long {
        val row = review(entry)
        return Duration
            .between((row["reviewed_at"] as Timestamp).toInstant(), (row["due_at"] as Timestamp).toInstant())
            .toDays()
    }

    private fun level(entry: Entry) = (review(entry)["level"] as Number).toInt()

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsByteArray)

    private fun ok(
        result: MvcResult,
        status: Int = 200,
    ): JsonNode {
        assertThat(result.response.status).describedAs(result.response.contentAsString).isEqualTo(status)
        return json(result)
    }

    private fun assertProblem(
        result: MvcResult,
        status: Int,
        code: String,
    ) {
        assertThat(ok(result, status)["code"].asText()).isEqualTo(code)
    }

    private fun startResult() =
        this.client.post("/api/practice/tests", this.session, """{"timeZone": "${this.zone.id}"}""")

    private fun start(status: Int = 201) = ok(startResult(), status)

    private fun get(testId: String) = ok(this.client.get("/api/practice/tests/$testId", this.session))

    private fun abandonResult(testId: String) =
        this.client.post("/api/practice/tests/$testId/abandon", this.session, "")

    private fun answerResult(
        testId: String,
        questionId: String,
        step: String,
        vararg response: String,
        elapsedMs: Int = 1000,
    ): MvcResult =
        this.client.post(
            "/api/practice/tests/$testId/questions/$questionId/answers",
            this.session,
            this.objectMapper.writeValueAsString(
                mapOf("step" to step, "response" to response.toList(), "elapsedMs" to elapsedMs),
            ),
        )

    private fun answer(
        test: JsonNode,
        step: String,
        vararg response: String,
        elapsedMs: Int = 1000,
    ) = ok(
        answerResult(test.testId(), test.questionId(), step, *response, elapsedMs = elapsedMs),
    )

    private fun answerRight(test: JsonNode): JsonNode {
        val exercise = test["currentQuestion"]["exercise"]
        return when {
            exercise["kind"].asText() == "CHOOSE_CORRECT" -> answer(test, "CHOOSE", this.chooseSentences.second)
            exercise["mode"].asText() == "WRITE" -> answer(test, "WRITE", "went")
            else -> answer(test, "CHOOSE", "went")
        }
    }

    private fun JsonNode.testId() = this["id"].asText()

    private fun JsonNode.questionId() = this["currentQuestion"]["id"].asText()

    private fun JsonNode.exercise() = this["currentQuestion"]["exercise"]

    private fun JsonNode.options(gap: Int = 0) = exercise()["gaps"][gap]["options"].map { it.asText() }

    private fun JsonNode.texts() = map { it.asText() }

    private fun entryOfQuestion(
        testId: String,
        number: Int,
    ): UUID =
        this.jdbcTemplate.queryForObject(
            "select entry_id from lessoner.practice_question where test_id = ? and position = ?",
            UUID::class.java,
            UUID.fromString(testId),
            number,
        )!!

    private fun entriesAsked(testId: String): List<UUID> =
        this.jdbcTemplate.queryForList(
            "select entry_id from lessoner.practice_question where test_id = ? order by position",
            UUID::class.java,
            UUID.fromString(testId),
        )

    private fun summary() = ok(this.client.get("/api/practice/summary?timeZone=${this.zone.id}", this.session))

    private fun tests() =
        this.jdbcTemplate.queryForObject("select count(*) from lessoner.practice_test", Int::class.java)

    private fun <T> simultaneously(vararg calls: () -> T): List<T> {
        val executor = Executors.newFixedThreadPool(calls.size)
        val barrier = CyclicBarrier(calls.size)
        return try {
            calls
                .map { call ->
                    executor.submit<T> {
                        barrier.await()
                        call()
                    }
                }.map { it.get() }
        } finally {
            executor.shutdown()
        }
    }

    // Preparing

    @Test
    fun givenFortyFiveDueEntries_whenStart_thenAsksTwentyDistinctOnesAndTheRestKeepWaiting() {
        repeat(45) { entry() }

        val test = start()

        assertThat(test["status"].asText()).isEqualTo("IN_PROGRESS")
        assertThat(test["questions"].asInt()).isEqualTo(20)
        assertThat(test["answered"].asInt()).isZero()
        assertThat(test["currentQuestion"]["number"].asInt()).isEqualTo(1)
        assertThat(entriesAsked(test.testId()).toSet()).hasSize(20)
        assertThat(summary()["dueEntries"].asInt()).isEqualTo(45)
    }

    @Test
    fun givenSixDueEntries_whenStart_thenAsksSix() {
        repeat(6) { entry() }

        assertThat(start()["questions"].asInt()).isEqualTo(6)
    }

    @Test
    fun givenATestInProgress_whenStartAgain_thenReturnsItWhereItWas() {
        repeat(20) { entry() }
        var test = start()
        repeat(7) { test = answerRight(test)["test"] }

        val again = start(200)

        assertThat(again.testId()).isEqualTo(test.testId())
        assertThat(again["answered"].asInt()).isEqualTo(7)
        assertThat(again["currentQuestion"]["number"].asInt()).isEqualTo(8)
        assertThat(tests()).isEqualTo(1)
    }

    @Test
    fun givenNothingToReview_whenStart_thenRespondsNothingToPracticeAndCreatesNothing() {
        reviewed(entry(), level = 2, daysLate = -5)
        entry("Same sentence." to "Same sentence.")

        assertProblem(startResult(), 409, "NOTHING_TO_PRACTICE")
        assertThat(tests()).isZero()
    }

    @Test
    fun givenTwoSimultaneousStarts_whenBothFinish_thenThereIsOneTest() {
        repeat(3) { entry() }

        val results = simultaneously({ startResult() }, { startResult() })

        assertThat(results.map { it.response.status }).containsExactlyInAnyOrder(201, 200)
        assertThat(results.map { json(it)["id"].asText() }.toSet()).hasSize(1)
        assertThat(tests()).isEqualTo(1)
    }

    @Test
    fun givenAnInvalidTimeZone_whenStart_thenRespondsBadRequestOnIt() {
        val body = ok(this.client.post("/api/practice/tests", this.session, """{"timeZone": "+01:00"}"""), 400)

        assertThat(body["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(body["errors"][0]["field"].asText()).isEqualTo("timeZone")
    }

    // Selection and order

    @Test
    fun givenLateTodayAndNewEntries_whenStart_thenAsksThemInThatOrder() {
        val new = entry(daysAgo = 30)
        val today = entry().also { reviewed(it, level = 1) }
        val late = entry().also { reviewed(it, level = 1, daysLate = 3) }

        val test = start()

        assertThat(entriesAsked(test.testId())).containsExactly(late.id.value, today.id.value, new.id.value)
    }

    @Test
    fun givenTheSameWait_whenStart_thenTheMostFailedComesFirst() {
        val once = entry().also { reviewed(it, level = 1, daysLate = 2, lapses = 1) }
        val often = entry().also { reviewed(it, level = 1, daysLate = 2, lapses = 4) }

        assertThat(entriesAsked(start().testId())).containsExactly(often.id.value, once.id.value)
    }

    @Test
    fun givenNewEntries_whenStart_thenTheTagWithMoreRecentErrorsComesFirst() {
        val tenses = tag("Tiempos verbales")
        val prepositions = tag("Preposiciones")
        val preposition = entry(tags = setOf(prepositions), daysAgo = 9)
        val tense = entry(tags = setOf(tenses), daysAgo = 8)
        repeat(8) { reviewed(entry(tags = setOf(tenses), daysAgo = 5), level = 1, daysLate = -5) }
        reviewed(entry(tags = setOf(prepositions), daysAgo = 5), level = 1, daysLate = -5)

        assertThat(entriesAsked(start().testId())).containsExactly(tense.id.value, preposition.id.value)
    }

    @Test
    fun givenMorePracticedEntriesThanFit_whenStart_thenTheNewOnesWait() {
        val practiced = List(22) { entry().also { reviewed(it, level = 1) } }
        repeat(5) { entry(daysAgo = 40) }

        val asked = entriesAsked(start().testId())

        assertThat(asked).hasSize(20).isSubsetOf(practiced.map { it.id.value })
    }

    // Exercises

    @Test
    fun givenAGapEntry_whenStart_thenOffersTheRightAnswerWhatWasSaidAndAMistakeOfATagInCommon() {
        val tenses = tag("Tiempos verbales")
        entry(tags = setOf(tenses)).also { reviewed(it, level = 1, daysLate = 1) }
        entry("She did go home." to "She went home.", tags = setOf(tenses))
            .also { reviewed(it, level = 1, daysLate = -5) }

        val test = start()

        assertThat(test.exercise()["kind"].asText()).isEqualTo("FILL_GAP")
        assertThat(test.exercise()["parts"].texts()).containsExactly("Yesterday I ", " to the supermarket.")
        assertThat(test.exercise()["sentences"]).isEmpty()
        assertThat(test.options()).containsExactlyInAnyOrder("went", "have gone", "did go")
    }

    @Test
    fun givenNoOtherEntryWithATagInCommon_whenStart_thenOffersTwoOptions() {
        entry(tags = setOf(tag("Tenses")))

        assertThat(start().options()).containsExactlyInAnyOrder("went", "have gone")
    }

    @Test
    fun givenAMissingWord_whenStart_thenNothingIsAnOption() {
        entry("I listen music every day." to "I listen to music every day.")

        assertThat(start().options()).containsExactlyInAnyOrder("to", "")
    }

    @Test
    fun givenTwoChangedParts_whenStart_thenAsksTwoGaps() {
        entry("I am living here from 2019." to "I have been living here since 2019.")

        val test = start()

        assertThat(test.exercise()["gaps"]).hasSize(2)
        assertThat(test.options(0)).contains("have been", "am")
        assertThat(test.options(1)).contains("since", "from")
    }

    @Test
    fun givenAnImprovementWithAnExtraWord_whenStart_thenAsksWhichSentenceSoundsRight() {
        entry(this.chooseSentences, type = EntryType.IMPROVEMENT)

        val test = start()

        assertThat(test["currentQuestion"]["entryType"].asText()).isEqualTo("IMPROVEMENT")
        assertThat(test.exercise()["kind"].asText()).isEqualTo("CHOOSE_CORRECT")
        assertThat(test.exercise()["sentences"].texts())
            .containsExactlyInAnyOrder(this.chooseSentences.first, this.chooseSentences.second)
    }

    private fun modeAt(
        level: Int,
        inTopTags: Boolean = false,
    ): JsonNode {
        val tags = if (inTopTags) setOf(tag("Tenses")) else emptySet()
        entry(tags = tags).also { reviewed(it, level = level) }
        return start()
    }

    @Test
    fun givenLevelTwo_whenStart_thenTheGapHasOptions() {
        assertThat(modeAt(2).exercise()["mode"].asText()).isEqualTo("CHOICE")
    }

    @Test
    fun givenLevelTwoOfATagWithManyErrors_whenStart_thenItIsWrittenWithoutOptions() {
        val test = modeAt(2, inTopTags = true)

        assertThat(test.exercise()["mode"].asText()).isEqualTo("WRITE")
        assertThat(test.exercise()["gaps"][0]["options"].isNull).isTrue()
    }

    @Test
    fun givenLevelThree_whenStart_thenItIsWritten() {
        assertThat(modeAt(3).exercise()["mode"].asText()).isEqualTo("WRITE")
    }

    @Test
    fun givenTwoReviewsFailedWriting_whenPracticingAgain_thenItHasOptionsUntilItIsRightTwice() {
        val entry = entry().also { reviewed(it, level = 3) }

        fun review(block: (JsonNode) -> Unit) {
            val test = start()
            block(test)
            makeDue(entry)
        }

        repeat(2) {
            review { test ->
                assertThat(test.exercise()["mode"].asText()).isEqualTo("WRITE")
                val retry = answer(test, "WRITE", "goed")
                answer(retry["test"], "HINT", "went")
            }
        }
        repeat(2) {
            review { test ->
                assertThat(test.exercise()["mode"].asText()).isEqualTo("CHOICE")
                answer(test, "CHOOSE", "went")
            }
        }

        assertThat(start().exercise()["mode"].asText()).isEqualTo("WRITE")
    }

    // Answering

    @Test
    fun givenTheThirdOfTwenty_whenTheCorrectSentenceIsChosen_thenItIsRightAndTheNextOneComes() {
        repeat(20) { entry(this.chooseSentences) }
        var test = start()
        repeat(2) { test = answerRight(test)["test"] }

        val result = answer(test, "CHOOSE", this.chooseSentences.second)

        assertThat(result["outcome"].asText()).isEqualTo("CORRECT")
        assertThat(result["correction"]["sentence"].asText()).isEqualTo(this.chooseSentences.second)
        assertThat(result["correction"]["answer"].texts()).containsExactly(this.chooseSentences.second)
        assertThat(result["test"]["answered"].asInt()).isEqualTo(3)
        assertThat(result["test"]["currentQuestion"]["number"].asInt()).isEqualTo(4)
    }

    @Test
    fun givenAGapWithOptions_whenWhatWasSaidIsChosen_thenItIsWrongWithTheWholeCorrection() {
        entry()

        val result = answer(start(), "CHOOSE", "have gone")

        assertThat(result["outcome"].asText()).isEqualTo("WRONG")
        assertThat(result["response"].texts()).containsExactly("have gone")
        val correction = result["correction"]
        assertThat(correction["sentence"].asText()).isEqualTo(this.gapSentences.second)
        assertThat(correction["answer"].texts()).containsExactly("went")
        assertThat(correction["explanation"].asText()).isEqualTo("Past simple with yesterday")
        assertThat(correction["changes"][0]["start"].asInt()).isEqualTo(12)
        assertThat(correction["changes"][0]["end"].asInt()).isEqualTo(16)
    }

    @Test
    fun givenAWrittenGap_whenFailedAndThenRightWithTheHint_thenItKeepsItsLevelAndAddsTheTime() {
        val entry = entry().also { reviewed(it, level = 3) }
        val test = start()

        val retry = answer(test, "WRITE", "goed", elapsedMs = 8000)

        assertThat(retry["outcome"].asText()).isEqualTo("RETRY")
        assertThat(retry["correction"].isNull).isTrue()
        assertThat(retry["test"]["answered"].asInt()).isZero()
        assertThat(retry["test"].questionId()).isEqualTo(test.questionId())
        assertThat(retry["test"]["currentQuestion"]["state"].asText()).isEqualTo("WRITE_FAILED")
        assertThat(retry["test"]["currentQuestion"]["writtenAttempt"].texts()).containsExactly("goed")
        assertThat(retry["test"].options()).contains("went", "have gone")
        val continued = get(test.testId())
        assertThat(continued["currentQuestion"]).isEqualTo(retry["test"]["currentQuestion"])

        val result = answer(retry["test"], "HINT", "went", elapsedMs = 3000)

        assertThat(result["outcome"].asText()).isEqualTo("CORRECT_WITH_HINT")
        assertThat(level(entry)).isEqualTo(3)
        assertThat(daysUntilDue(entry)).isEqualTo(7)
        val question =
            this.jdbcTemplate.queryForMap("select elapsed_ms, hint_used from lessoner.practice_question")
        assertThat(question["elapsed_ms"]).isEqualTo(11000)
        assertThat(question["hint_used"]).isEqualTo(true)
    }

    @Test
    fun givenAFailedWriting_whenTheSolutionIsSeen_thenItIsWrongAndTheQuestionIsClosed() {
        val entry = entry().also { reviewed(it, level = 3) }
        val retry = answer(start(), "WRITE", "goed")

        val result = answer(retry["test"], "SOLUTION")

        assertThat(result["outcome"].asText()).isEqualTo("WRONG")
        assertThat(result["correction"]["answer"].texts()).containsExactly("went")
        assertThat(result["test"]["status"].asText()).isEqualTo("COMPLETED")
        assertThat(level(entry)).isEqualTo(1)
    }

    @Test
    fun givenAWrittenGap_whenWrittenWithOtherCapitalsAndAPeriod_thenItIsRight() {
        entry().also { reviewed(it, level = 3) }

        assertThat(answer(start(), "WRITE", "Went.")["outcome"].asText()).isEqualTo("CORRECT")
    }

    @Test
    fun givenTwoGaps_whenOnlyOneIsRight_thenItIsWrong() {
        entry("I am living here from 2019." to "I have been living here since 2019.")

        assertThat(answer(start(), "CHOOSE", "have been", "from")["outcome"].asText()).isEqualTo("WRONG")
    }

    @Test
    fun givenAStepThatDoesNotFit_whenAnswer_thenRespondsInvalidAndNothingChanges() {
        entry()
        val test = start()

        listOf("HINT" to "went", "WRITE" to "went", "CHOOSE" to "did go").forEach { (step, response) ->
            assertProblem(
                answerResult(test.testId(), test.questionId(), step, response),
                400,
                "INVALID_PRACTICE_ANSWER",
            )
        }

        assertThat(get(test.testId())).isEqualTo(test)
    }

    // Levels

    @Test
    fun givenANewEntry_whenRight_thenItIsAtLevelTwoAndDueInThreeDays() {
        val entry = entry()

        answer(start(), "CHOOSE", "went")

        assertThat(level(entry)).isEqualTo(2)
        assertThat(daysUntilDue(entry)).isEqualTo(3)
    }

    @Test
    fun givenLevelFive_whenRight_thenItIsMasteredAndDueInSixtyDays() {
        val entry = entry().also { reviewed(it, level = 5) }

        answer(start(), "WRITE", "went")

        assertThat(review(entry)["mastered"]).isEqualTo(true)
        assertThat(daysUntilDue(entry)).isEqualTo(60)
    }

    @Test
    fun givenAMasteredEntry_whenWrong_thenItGoesBackToLevelOneDueTheNextDay() {
        val entry = entry().also { reviewed(it, level = 5, mastered = true) }

        answer(answer(start(), "WRITE", "goed")["test"], "HINT", "have gone")

        assertThat(level(entry)).isEqualTo(1)
        assertThat(review(entry)["mastered"]).isEqualTo(false)
        assertThat(review(entry)["lapses"]).isEqualTo(1)
        assertThat(daysUntilDue(entry)).isEqualTo(1)
    }

    // Progress, order, retries and the end

    @Test
    fun givenSevenAnswers_whenTheAppIsLeft_thenTheSummaryBringsTheTestAndTheLevelsAreSaved() {
        repeat(20) { entry() }
        var test = start()
        repeat(7) { test = answerRight(test)["test"] }

        val summary = summary()

        assertThat(summary["inProgressTest"]["id"].asText()).isEqualTo(test.testId())
        assertThat(summary["inProgressTest"]["answered"].asInt()).isEqualTo(7)
        assertThat(summary["newEntries"].asInt()).isEqualTo(13)
        assertThat(summary["finishedClassesSinceLastPractice"].asInt()).isZero()
    }

    @Test
    fun givenAQuestionThatIsNotTheCurrentOne_whenAnswer_thenItIsNotAvailable() {
        repeat(3) { entry() }
        val test = start()
        val third =
            this.jdbcTemplate.queryForObject(
                "select id from lessoner.practice_question where position = 3",
                UUID::class.java,
            )

        assertProblem(
            answerResult(test.testId(), third.toString(), "CHOOSE", "went"),
            409,
            "PRACTICE_QUESTION_UNAVAILABLE",
        )
        assertProblem(
            answerResult(test.testId(), UUID.randomUUID().toString(), "CHOOSE", "went"),
            404,
            "PRACTICE_QUESTION_NOT_FOUND",
        )
    }

    @Test
    fun givenAnAnsweredQuestion_whenSentAgain_thenRespondsTheSameAndCountsOnce() {
        val entry = entry()
        entry(daysAgo = 5)
        val test = start()
        val first = answer(test, "CHOOSE", "went", elapsedMs = 500)

        val again = answer(test, "CHOOSE", "went", elapsedMs = 500)

        assertThat(again).isEqualTo(first)
        assertThat(level(entry)).isEqualTo(2)
        assertThat(again["test"]["answered"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenAFailedWriting_whenWriteIsSentAgain_thenRespondsRetryWithoutAddingTime() {
        entry().also { reviewed(it, level = 3) }
        val test = start()
        val first = answer(test, "WRITE", "goed")

        val again = answer(test, "WRITE", "goed")

        assertThat(again).isEqualTo(first)
        assertThat(
            this.jdbcTemplate.queryForObject("select elapsed_ms from lessoner.practice_question", Int::class.java),
        ).isEqualTo(1000)
    }

    @Test
    fun givenTheSameAnswerTwiceAtOnce_whenBothFinish_thenItCountsOnce() {
        val entry = entry().also { reviewed(it, level = 2) }
        entry(daysAgo = 5)
        val test = start()

        val results =
            simultaneously(
                { answerResult(test.testId(), test.questionId(), "CHOOSE", "went") },
                { answerResult(test.testId(), test.questionId(), "CHOOSE", "went") },
            )

        assertThat(results.map { it.response.status }).containsExactly(200, 200)
        assertThat(json(results[0])).isEqualTo(json(results[1]))
        assertThat(level(entry)).isEqualTo(3)
    }

    @Test
    fun givenTheLastQuestion_whenAnsweredAndSentAgain_thenTheTestIsCompletedAndRespondsTheSame() {
        repeat(20) { entry() }
        var test = start()
        repeat(19) { test = answerRight(test)["test"] }

        val last = answer(test, "CHOOSE", "went")
        val again = answer(test, "CHOOSE", "went")

        assertThat(last["test"]["status"].asText()).isEqualTo("COMPLETED")
        assertThat(last["test"]["answered"].asInt()).isEqualTo(20)
        assertThat(last["test"]["currentQuestion"].isNull).isTrue()
        assertThat(again).isEqualTo(last)
        assertThat(summary()["inProgressTest"].isNull).isTrue()
        assertProblem(abandonResult(test.testId()), 409, "PRACTICE_TEST_FINISHED")
    }

    @Test
    fun givenATestWithTwoAnswers_whenAbandoned_thenTheyStayAndTheOthersKeepWaiting() {
        repeat(20) { entry() }
        var test = start()
        repeat(2) { test = answerRight(test)["test"] }

        val abandoned = ok(abandonResult(test.testId()))
        val again = ok(abandonResult(test.testId()))

        assertThat(abandoned["status"].asText()).isEqualTo("ABANDONED")
        assertThat(again).isEqualTo(abandoned)
        assertThat(get(test.testId())).isEqualTo(abandoned)
        assertThat(summary()["inProgressTest"].isNull).isTrue()
        assertThat(summary()["dueEntries"].asInt()).isEqualTo(18)
        assertThat(
            this.jdbcTemplate.queryForObject("select count(*) from lessoner.review_item", Int::class.java),
        ).isEqualTo(2)
        assertProblem(
            answerResult(test.testId(), test.questionId(), "CHOOSE", "went"),
            409,
            "PRACTICE_TEST_FINISHED",
        )
        assertThat(start()["questions"].asInt()).isEqualTo(18)
    }

    // Edited and deleted entries

    private fun edit(
        entryId: UUID,
        body: String,
    ) = ok(this.client.patch("/api/entries/$entryId", this.session, body))

    private fun delete(entryId: UUID) {
        assertThat(
            this.client
                .delete("/api/entries/$entryId", this.session)
                .response.status,
        ).isEqualTo(204)
    }

    @Test
    fun givenAReviewedEntry_whenItsSentenceIsEdited_thenItIsNewAgain() {
        val entry = entry().also { reviewed(it, level = 4, daysLate = -5) }

        edit(entry.id.value, """{"correctedText": "Yesterday I went to the market."}""")

        assertThat(summary()["newEntries"].asInt()).isEqualTo(1)
    }

    @Test
    fun givenAReviewedEntry_whenItsExplanationIsEdited_thenItKeepsItsLevel() {
        val entry = entry().also { reviewed(it, level = 4, daysLate = -5) }

        edit(entry.id.value, """{"explanation": "Another explanation", "type": "IMPROVEMENT"}""")

        assertThat(level(entry)).isEqualTo(4)
    }

    @Test
    fun givenSevenAnswers_whenTheEntryOfTheTwelfthIsDeleted_thenItIsSkipped() {
        repeat(20) { entry() }
        var test = start()
        repeat(7) { test = answerRight(test)["test"] }
        val twelfth = entryOfQuestion(test.testId(), 12)

        delete(twelfth)

        val after = get(test.testId())
        assertThat(after["questions"].asInt()).isEqualTo(19)
        assertThat(after["currentQuestion"]["number"].asInt()).isEqualTo(8)
        assertThat(summary()["inProgressTest"]["questions"].asInt()).isEqualTo(19)
    }

    @Test
    fun givenTheCurrentQuestion_whenItsSentenceIsEdited_thenTheNextOneIsCurrent() {
        repeat(3) { entry() }
        val test = start()

        edit(entryOfQuestion(test.testId(), 1), """{"originalText": "Yesterday I have went to the supermarket."}""")

        val after = get(test.testId())
        assertThat(after["questions"].asInt()).isEqualTo(2)
        assertThat(after["currentQuestion"]["number"].asInt()).isEqualTo(1)
        assertThat(after.questionId()).isNotEqualTo(test.questionId())
        assertProblem(
            answerResult(test.testId(), test.questionId(), "CHOOSE", "went"),
            409,
            "PRACTICE_QUESTION_UNAVAILABLE",
        )
    }

    @Test
    fun givenAnAnsweredQuestion_whenItsEntryIsDeletedAndThenPurged_thenItStillCounts() {
        val first = entry()
        val second = entry(daysAgo = 5)
        val third = entry(daysAgo = 4)
        val test = start()
        val answered = answer(test, "CHOOSE", "went")

        delete(first.id.value)
        delete(second.id.value)

        val after = get(test.testId())
        assertThat(after["answered"].asInt()).isEqualTo(1)
        assertThat(after["questions"].asInt()).isEqualTo(2)
        assertThat(after.testId()).isEqualTo(test.testId())
        assertThat(answer(test, "CHOOSE", "went")["correction"]).isEqualTo(answered["correction"])
        assertThat(entriesAsked(test.testId())).containsExactly(null, second.id.value, third.id.value)
    }

    @Test
    fun givenNothingAnswered_whenEveryEntryIsDeleted_thenTheTestDisappears() {
        val entry = entry()
        val test = start()

        delete(entry.id.value)

        assertThat(tests()).isZero()
        assertProblem(
            this.client.get("/api/practice/tests/${test.testId()}", this.session),
            404,
            "PRACTICE_TEST_NOT_FOUND",
        )
    }

    @Test
    fun givenSomeAnswers_whenTheOnlyPendingEntryIsDeleted_thenTheTestIsCompleted() {
        entry()
        val last = entry(daysAgo = 5)
        val test = start()
        answer(test, "CHOOSE", "went")

        delete(last.id.value)

        assertThat(get(test.testId())["status"].asText()).isEqualTo("COMPLETED")
        assertThat(summary()["inProgressTest"].isNull).isTrue()
    }

    @Test
    fun givenADeletedEntry_whenItIsRestored_thenItKeepsItsLevelAndIsAskedInTheNextTestOnly() {
        val reviewed = entry().also { reviewed(it, level = 4) }
        val other = entry(daysAgo = 5)
        val test = start()

        delete(reviewed.id.value)
        assertThat(
            this.client
                .post("/api/entries/${reviewed.id.value}/restore", this.session, "")
                .response.status,
        ).isEqualTo(200)

        assertThat(level(reviewed)).isEqualTo(4)
        assertThat(get(test.testId())["questions"].asInt()).isEqualTo(1)
        ok(abandonResult(test.testId()))
        assertThat(entriesAsked(start().testId())).containsExactly(reviewed.id.value, other.id.value)
    }

    @Test
    fun givenAnAnswerAndADeletionAtOnce_whenBothFinish_thenNeitherFails() {
        repeat(10) {
            cleanState()
            val asked = entry()
            entry(daysAgo = 5)
            val test = start()

            val results =
                simultaneously(
                    { answerResult(test.testId(), test.questionId(), "CHOOSE", "went").response.status },
                    {
                        this.client
                            .delete("/api/entries/${asked.id.value}", this.session)
                            .response.status
                    },
                )

            assertThat(results[0]).isIn(200, 409)
            assertThat(results[1]).isEqualTo(204)
        }
    }

    // Access

    @Test
    fun givenAnotherOwnersTest_whenReadAnsweredOrAbandoned_thenItIsNotFound() {
        val testId = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.practice_test (id, owner_id, started_at, questions, answered) " +
                "values (?, ?, now(), 1, 0)",
            testId,
            this.otherOwner.value,
        )

        assertProblem(this.client.get("/api/practice/tests/$testId", this.session), 404, "PRACTICE_TEST_NOT_FOUND")
        assertProblem(
            answerResult(testId.toString(), UUID.randomUUID().toString(), "CHOOSE", "went"),
            404,
            "PRACTICE_TEST_NOT_FOUND",
        )
        assertProblem(abandonResult(testId.toString()), 404, "PRACTICE_TEST_NOT_FOUND")
    }

    @Test
    fun givenAnotherOwnersEntries_whenStart_thenTheyAreNeitherAskedNorOffered() {
        val tag = tag("Tenses")
        val mine = entry(tags = setOf(tag))
        entry("She did go home." to "She went home.", tags = setOf(tag), ownerId = this.otherOwner)

        val test = start()

        assertThat(entriesAsked(test.testId())).containsExactly(mine.id.value)
        assertThat(test.options()).containsExactlyInAnyOrder("went", "have gone")
    }

    @Test
    fun givenNoSessionOrNoCsrf_whenCalled_thenRespondsUnauthorizedOrForbidden() {
        val id = UUID.randomUUID()
        val posts =
            mapOf(
                "/api/practice/tests" to """{"timeZone": "Europe/Madrid"}""",
                "/api/practice/tests/$id/questions/$id/answers" to
                    """{"step": "CHOOSE", "response": ["a"], "elapsedMs": 1}""",
                "/api/practice/tests/$id/abandon" to "",
            )

        posts.forEach { (path, body) ->
            assertProblem(this.client.post(path, session = null, body = body), 401, "UNAUTHENTICATED")
            assertProblem(this.client.post(path, this.session, body, csrf = null), 403, "ACCESS_DENIED")
        }
        assertProblem(this.client.get("/api/practice/tests/$id", session = null), 401, "UNAUTHENTICATED")
    }
}
