package com.proactivedevs.lessoner.entries

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@IntegrationTest
class EntriesIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    private lateinit var client: AuthClient
    private lateinit var session: Cookie
    private val key = UUID.randomUUID().toString()

    @BeforeEach
    fun logIn() {
        this.jdbcTemplate.update("delete from lessoner.entry where class_session_id is not null")
        this.jdbcTemplate.update("delete from lessoner.class_session")
        this.client = AuthClient(this.mockMvc)
        this.session = this.client.newSession()
    }

    private fun register(
        body: String,
        key: String? = this.key,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ): MvcResult =
        this.client.post(
            "/api/entries",
            session,
            body,
            headers = key?.let { mapOf("Idempotency-Key" to it) } ?: emptyMap(),
            csrf = csrf,
        )

    private fun body(
        original: String = "I have 30 years",
        corrected: String = "I am 30 years old",
        extra: String = "",
    ) = """{"originalText": "$original", "correctedText": "$corrected"$extra}"""

    private fun tagId(name: String): String =
        this.objectMapper
            .readTree(
                this.client
                    .get("/api/tags", this.session)
                    .response.contentAsString,
            ).first { it["name"].asText() == name }["id"]
            .asText()

    private fun tagIds(vararg ids: String) = ",\"tagIds\": [${ids.joinToString(",") { "\"$it\"" }}]"

    private fun insertTagOfOtherOwner(): String {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.tag (id, owner_id, name, color, created_at) values (?, ?, ?, 'RED', now())",
            id,
            UUID.randomUUID(),
            "Ajena ${UUID.randomUUID()}".take(40),
        )
        return id.toString()
    }

    private fun tagNames(entry: JsonNode) = entry["tags"].map { it["name"].asText() }

    private fun explanation(text: String) = ",\"explanation\": \"$text\""

    private fun json(result: MvcResult): JsonNode = this.objectMapper.readTree(result.response.contentAsString)

    private fun insertSession(
        ownerId: String = TestAuth.OWNER_ID,
        endedAt: Instant? = null,
    ): UUID {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.class_session (id, owner_id, started_at, ended_at) values (?, ?::uuid, ?, ?)",
            id,
            ownerId,
            Timestamp.from(Instant.now().minusSeconds(3600)),
            endedAt?.let(Timestamp::from),
        )
        return id
    }

    private fun classSession(id: Any?) = ",\"classSession\": {\"id\": ${id?.let { "\"$it\"" } ?: "null"}}"

    private fun finishedSession() = insertSession(endedAt = Instant.now().minusSeconds(60))

    private fun entriesOf(classSessionId: UUID): List<String> =
        json(this.client.get("/api/class-sessions/$classSessionId/entries", this.session))["entries"]
            .map { it["id"].asText() }

    private fun countRows(key: String = this.key) =
        this.jdbcTemplate.queryForObject(
            "select count(*) from lessoner.entry where idempotency_key = ?::uuid",
            Int::class.java,
            key,
        )

    @Test
    fun register_withBothTexts_createsAPendingEntryOfTheOwnerWithTheDateOfNow() {
        val before = Instant.now()

        // When
        val result = register(body())

        // Then
        assertThat(result.response.status).isEqualTo(201)
        val entry = json(result)
        assertThat(entry["originalText"].asText()).isEqualTo("I have 30 years")
        assertThat(entry["correctedText"].asText()).isEqualTo("I am 30 years old")
        assertThat(entry["explanation"].isNull).isTrue()
        assertThat(entry["pending"].asBoolean()).isTrue()
        val occurredAt = Instant.parse(entry["occurredAt"].asText())
        assertThat(occurredAt).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1))
        assertThat(entry["createdAt"].asText()).isEqualTo(entry["occurredAt"].asText())
        assertThat(entry["updatedAt"].asText()).isEqualTo(entry["occurredAt"].asText())
        val ownerId =
            this.jdbcTemplate.queryForObject(
                "select owner_id::text from lessoner.entry where id = ?::uuid",
                String::class.java,
                entry["id"].asText(),
            )
        assertThat(ownerId).isEqualTo(TestAuth.OWNER_ID)
    }

    @Test
    fun register_withExplanation_createsACompleteEntry() {
        // When
        val entry =
            json(register(body(extra = explanation("Age goes with the verb to be") + tagIds(tagId("Gramática")))))

        // Then
        assertThat(entry["explanation"].asText()).isEqualTo("Age goes with the verb to be")
        assertThat(entry["pending"].asBoolean()).isFalse()
    }

    @Test
    fun register_withSurroundingSpaces_trimsThemAndTreatsBlankExplanationAsAbsent() {
        // When
        val entry = json(register(body(original = "  I have 30 years  ", extra = explanation("   "))))

        // Then
        assertThat(entry["originalText"].asText()).isEqualTo("I have 30 years")
        assertThat(entry["explanation"].isNull).isTrue()
    }

    @Test
    fun register_withBlankOrTooLongFields_respondsBadRequestAndCreatesNothing() {
        // When
        val blank = register(body(original = "  ", corrected = ""))
        val tooLong = register(body(extra = ""","explanation": "${"a".repeat(2001)}""""))
        val longText = register(body(original = "a".repeat(501)))

        // Then
        assertThat(blank.response.status).isEqualTo(400)
        assertThat(json(blank)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        val blankFields = json(blank)["errors"].map { it["field"].asText() }.toSet()
        assertThat(blankFields).containsExactlyInAnyOrder("originalText", "correctedText")
        assertThat(tooLong.response.status).isEqualTo(400)
        assertThat(json(tooLong)["errors"][0]["field"].asText()).isEqualTo("explanation")
        assertThat(longText.response.status).isEqualTo(400)
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withOccurredAtInTheBody_ignoresIt() {
        // When
        val entry = json(register(body(extra = ",\"occurredAt\": \"2020-01-01T00:00:00Z\", \"unknown\": 1")))

        // Then
        assertThat(Instant.parse(entry["occurredAt"].asText())).isAfter(Instant.now().minus(Duration.ofMinutes(1)))
    }

    @Test
    fun register_repeatingKeyAndContent_respondsOkWithTheSameEntryAndOneRow() {
        // Given
        val first = register(body())

        // When
        val second = register(body(original = " I have 30 years "))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)).isEqualTo(json(first))
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun register_repeatingKeyWithOtherContent_respondsConflictAndKeepsTheEntry() {
        // Given
        register(body())

        // When
        val result = register(body(corrected = "I'm 30"))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED")
        val stored =
            this.jdbcTemplate.queryForObject(
                "select corrected_text from lessoner.entry where idempotency_key = ?::uuid",
                String::class.java,
                this.key,
            )
        assertThat(stored).isEqualTo("I am 30 years old")
    }

    @Test
    fun register_withAnActiveSession_putsTheEntryInIt() {
        // Given
        val active = insertSession()

        // When
        val entry = json(register(body()))

        // Then
        assertThat(entry["classSessionId"].asText()).isEqualTo(active.toString())
        val stored =
            this.jdbcTemplate.queryForObject(
                "select class_session_id from lessoner.entry where id = ?::uuid",
                UUID::class.java,
                entry["id"].asText(),
            )
        assertThat(stored).isEqualTo(active)
    }

    @Test
    fun register_withoutActiveSession_leavesTheEntryWithoutOne() {
        // Given
        insertSession(endedAt = Instant.now().minusSeconds(60))

        // When
        val entry = json(register(body()))

        // Then
        assertThat(entry.has("classSessionId")).isTrue()
        assertThat(entry["classSessionId"].isNull).isTrue()
    }

    @Test
    fun register_withAnActiveSessionOfAnotherOwner_leavesTheEntryWithoutSession() {
        // Given
        insertSession(ownerId = UUID.randomUUID().toString())

        // When
        val entry = json(register(body()))

        // Then
        assertThat(entry["classSessionId"].isNull).isTrue()
    }

    @Test
    fun register_repeatingKeyAfterTheSessionFinished_respondsOkWithTheSameSession() {
        // Given
        val active = insertSession()
        val first = register(body())
        this.jdbcTemplate.update("update lessoner.class_session set ended_at = now() where id = ?", active)

        // When
        val second = register(body())

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)["classSessionId"].asText()).isEqualTo(active.toString())
        assertThat(json(second)).isEqualTo(json(first))
    }

    @Test
    fun register_withSimultaneousRequestsOfTheSameKey_createsOneEntry() {
        // Given
        val pool = Executors.newFixedThreadPool(5)
        val csrfs = List(5) { this.client.newCsrfCookie() }

        // When
        val statuses =
            try {
                pool
                    .invokeAll(csrfs.map { csrf -> Callable { register(body(), csrf = csrf).response.status } })
                    .map { it.get() }
            } finally {
                pool.shutdown()
            }

        // Then
        assertThat(statuses.count { it == 201 }).isEqualTo(1)
        assertThat(statuses.count { it == 200 }).isEqualTo(4)
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun register_withoutKeyOrWithAnInvalidOne_respondsBadRequestNamingTheHeader() {
        // When
        val missing = register(body(), key = null)
        val invalid = register(body(), key = "abc")

        // Then
        listOf(missing, invalid).forEach {
            assertThat(it.response.status).isEqualTo(400)
            assertThat(json(it)["code"].asText()).isEqualTo("VALIDATION_ERROR")
            assertThat(json(it)["errors"][0]["field"].asText()).isEqualTo("Idempotency-Key")
        }
    }

    @Test
    fun register_withKeyUsedByOtherOwner_createsANewEntry() {
        // Given
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint) values (?, ?, 'x', 'y', now(), now(), now(), ?, ?)",
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.fromString(this.key),
            "0".repeat(64),
        )

        // When
        val result = register(body())

        // Then
        assertThat(result.response.status).isEqualTo(201)
        assertThat(countRows()).isEqualTo(2)
    }

    @Test
    fun register_withoutSession_respondsUnauthorizedAndCreatesNothing() {
        // When
        val result = register(body(), session = null)

        // Then
        assertThat(result.response.status).isEqualTo(401)
        assertThat(json(result)["code"].asText()).isEqualTo("UNAUTHENTICATED")
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withoutCsrfToken_respondsForbiddenAndCreatesNothing() {
        // When
        val result = register(body(), csrf = null)

        // Then
        assertThat(result.response.status).isEqualTo(403)
        assertThat(json(result)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(countRows()).isZero()
    }

    private fun edit(
        id: String,
        body: String,
        session: Cookie? = this.session,
        csrf: Cookie? = this.client.newCsrfCookie(),
    ): MvcResult = this.client.patch("/api/entries/$id", session, body, csrf)

    private fun registerEntry(
        original: String = "I have 30 years",
        extra: String = "",
    ): JsonNode = json(register(body(original = original, extra = extra), key = UUID.randomUUID().toString()))

    private fun insertEntryOfOtherOwner(): String {
        val id = UUID.randomUUID()
        this.jdbcTemplate.update(
            "insert into lessoner.entry (id, owner_id, original_text, corrected_text, occurred_at, created_at, " +
                "updated_at, idempotency_key, request_fingerprint) values (?, ?, 'x', 'y', now(), now(), now(), ?, ?)",
            id,
            UUID.randomUUID(),
            UUID.randomUUID(),
            "0".repeat(64),
        )
        return id.toString()
    }

    private fun storedEntry(id: String): Map<String, Any?> =
        this.jdbcTemplate.queryForMap("select * from lessoner.entry where id = ?::uuid", id)

    @Test
    fun edit_withCorrectedTextOnly_changesItAndKeepsTheRest() {
        // Given
        val created = registerEntry(extra = explanation("Age goes with to be"))

        // When
        val result = edit(created["id"].asText(), """{"correctedText": "  I am thirty  "}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val entry = json(result)
        assertThat(entry["correctedText"].asText()).isEqualTo("I am thirty")
        assertThat(entry["originalText"].asText()).isEqualTo("I have 30 years")
        assertThat(entry["explanation"].asText()).isEqualTo("Age goes with to be")
        assertThat(entry["occurredAt"]).isEqualTo(created["occurredAt"])
        assertThat(entry["createdAt"]).isEqualTo(created["createdAt"])
    }

    @Test
    fun edit_withEveryField_changesAllOfThem() {
        // Given
        val created = registerEntry()

        // When
        val entry =
            json(
                edit(
                    created["id"].asText(),
                    """{"originalText": "I has 30", "correctedText": "I am 30", "explanation": "To be"}""",
                ),
            )

        // Then
        assertThat(entry["originalText"].asText()).isEqualTo("I has 30")
        assertThat(entry["correctedText"].asText()).isEqualTo("I am 30")
        assertThat(entry["explanation"].asText()).isEqualTo("To be")
    }

    @Test
    fun edit_completingAndRemovingTheExplanationOfAnEntryWithTags_recalculatesPending() {
        // Given
        val created = registerEntry()
        val id = created["id"].asText()

        edit(id, """{"tagIds": ["${tagId("Gramática")}"]}""")

        // When
        val completed = json(edit(id, """{"explanation": "Age goes with the verb to be"}"""))
        val removed = json(edit(id, """{"explanation": "   "}"""))

        // Then
        assertThat(created["pending"].asBoolean()).isTrue()
        assertThat(completed["pending"].asBoolean()).isFalse()
        assertThat(removed["pending"].asBoolean()).isTrue()
        assertThat(removed["explanation"].isNull).isTrue()
    }

    @Test
    fun edit_withChanges_movesUpdatedAtAndRepeatingItDoesNot() {
        // Given
        val created = registerEntry()
        val id = created["id"].asText()
        val request = """{"explanation": "Age goes with the verb to be"}"""

        // When
        val first = json(edit(id, request))
        val repeated = json(edit(id, request))

        // Then
        val updatedAt = Instant.parse(first["updatedAt"].asText())
        assertThat(updatedAt).isAfter(Instant.parse(created["createdAt"].asText()))
        assertThat(repeated).isEqualTo(first)
    }

    @Test
    fun edit_withEmptyBodyOrSameValues_changesNothing() {
        // Given
        val created = registerEntry()
        val id = created["id"].asText()

        // When
        val empty = json(edit(id, "{}"))
        val same = json(edit(id, """{"correctedText": " I am 30 years old "}"""))

        // Then
        assertThat(empty).isEqualTo(created)
        assertThat(same).isEqualTo(created)
    }

    @Test
    fun edit_withInvalidFields_respondsBadRequestAndChangesNothing() {
        // Given
        val created = registerEntry()
        val id = created["id"].asText()

        // When
        val result =
            edit(id, """{"correctedText": "   ", "originalText": "${"a".repeat(501)}", "explanation": "Valid"}""")
        val tooLong = edit(id, """{"explanation": "${"a".repeat(2001)}"}""")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(result)["errors"].map { it["field"].asText() }.toSet())
            .containsExactlyInAnyOrder("correctedText", "originalText")
        assertThat(tooLong.response.status).isEqualTo(400)
        val stored = storedEntry(id)
        assertThat(stored["explanation"]).isNull()
        assertThat(stored["corrected_text"]).isEqualTo("I am 30 years old")
    }

    @Test
    fun edit_withDatesAndUnknownPropertiesInTheBody_ignoresThem() {
        // Given
        val created = registerEntry()

        // When
        val entry =
            json(
                edit(
                    created["id"].asText(),
                    """{"correctedText": "I am thirty", "occurredAt": "2020-01-01T00:00:00Z", "unknown": 1}""",
                ),
            )

        // Then
        assertThat(entry["correctedText"].asText()).isEqualTo("I am thirty")
        assertThat(entry["occurredAt"]).isEqualTo(created["occurredAt"])
    }

    @Test
    fun edit_ofEntryOfOtherOwnerOrMissing_respondsNotFoundAndChangesNothing() {
        // Given
        val otherId = insertEntryOfOtherOwner()

        // When
        val other = edit(otherId, """{"correctedText": "hacked"}""")
        val missing = edit(UUID.randomUUID().toString(), """{"correctedText": "x"}""")

        // Then
        listOf(other, missing).forEach {
            assertThat(it.response.status).isEqualTo(404)
            assertThat(json(it)["code"].asText()).isEqualTo("ENTRY_NOT_FOUND")
        }
        assertThat(storedEntry(otherId)["corrected_text"]).isEqualTo("y")
    }

    @Test
    fun edit_withIdThatIsNotAUuid_respondsBadRequestOnId() {
        // When
        val result = edit("abc", "{}")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(result)["errors"][0]["field"].asText()).isEqualTo("id")
    }

    @Test
    fun edit_withoutSessionOrCsrfToken_respondsUnauthorizedOrForbiddenAndChangesNothing() {
        // Given
        val id = registerEntry()["id"].asText()
        val body = """{"correctedText": "changed"}"""

        // When
        val noSession = edit(id, body, session = null)
        val noCsrf = edit(id, body, csrf = null)

        // Then
        assertThat(noSession.response.status).isEqualTo(401)
        assertThat(json(noSession)["code"].asText()).isEqualTo("UNAUTHENTICATED")
        assertThat(noCsrf.response.status).isEqualTo(403)
        assertThat(json(noCsrf)["code"].asText()).isEqualTo("ACCESS_DENIED")
        assertThat(storedEntry(id)["corrected_text"]).isEqualTo("I am 30 years old")
    }

    @Test
    fun edit_withSimultaneousEditsOfDifferentFields_keepsBoth() {
        // Given
        val id = registerEntry()["id"].asText()
        val pool = Executors.newFixedThreadPool(2)
        val csrfs = List(2) { this.client.newCsrfCookie() }
        val bodies = listOf("""{"explanation": "Age goes with to be"}""", """{"correctedText": "I am thirty"}""")

        // When
        val statuses =
            try {
                pool
                    .invokeAll(
                        bodies.mapIndexed { i, b -> Callable { edit(id, b, csrf = csrfs[i]).response.status } },
                    ).map { it.get() }
            } finally {
                pool.shutdown()
            }

        // Then
        assertThat(statuses).containsOnly(200)
        val stored = storedEntry(id)
        assertThat(stored["explanation"]).isEqualTo("Age goes with to be")
        assertThat(stored["corrected_text"]).isEqualTo("I am thirty")
    }

    @Test
    fun register_repeatingTheOriginalRequestAfterEditing_respondsWithTheEditedEntryAndOneRow() {
        // Given
        val first = register(body())
        val id = json(first)["id"].asText()
        edit(id, """{"explanation": "Age goes with the verb to be"}""")

        // When
        val repeated = register(body())

        // Then
        assertThat(repeated.response.status).isEqualTo(200)
        assertThat(json(repeated)["id"].asText()).isEqualTo(id)
        assertThat(json(repeated)["explanation"].asText()).isEqualTo("Age goes with the verb to be")
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun register_withTags_returnsThemOrderedByNameAndStoresThem() {
        // Given
        val ids = tagIds(tagId("Vocabulario"), tagId("Artículos"), tagId("Gramática"))

        // When
        val result = register(body(extra = ids))

        // Then
        assertThat(result.response.status).isEqualTo(201)
        val entry = json(result)
        assertThat(tagNames(entry)).containsExactly("Artículos", "Gramática", "Vocabulario")
        assertThat(entry["tags"][0]["color"].asText()).isEqualTo("LIME")
        assertThat(entry["tags"][0]["id"].asText()).isEqualTo(tagId("Artículos"))
        assertThat(entry["pending"].asBoolean()).isTrue()
        val stored =
            this.jdbcTemplate.queryForObject(
                "select count(*) from lessoner.entry_tag where entry_id = ?::uuid",
                Int::class.java,
                entry["id"].asText(),
            )
        assertThat(stored).isEqualTo(3)
    }

    @Test
    fun register_withoutTagsOrWithAnEmptyList_returnsEmptyTags() {
        // When
        val absent = json(register(body(), key = UUID.randomUUID().toString()))
        val empty = json(register(body(extra = ",\"tagIds\": []"), key = UUID.randomUUID().toString()))

        // Then
        assertThat(absent["tags"]).isEmpty()
        assertThat(empty["tags"]).isEmpty()
    }

    @Test
    fun register_withRepeatedTag_countsItOnce() {
        // When
        val grammar = tagId("Gramática")
        val entry = json(register(body(extra = tagIds(grammar, grammar))))

        // Then
        assertThat(tagNames(entry)).containsExactly("Gramática")
    }

    @Test
    fun register_withTagOfOtherOwnerOrMissing_respondsNotFoundWithTheMissingIdsAndCreatesNothing() {
        // Given
        val other = insertTagOfOtherOwner()
        val missing = UUID.randomUUID().toString()

        // When
        val ofOther = register(body(extra = tagIds(tagId("Gramática"), other)))
        val unknown = register(body(extra = tagIds(tagId("Gramática"), missing)))

        // Then
        assertThat(ofOther.response.status).isEqualTo(404)
        assertThat(json(ofOther)["code"].asText()).isEqualTo("TAG_NOT_FOUND")
        assertThat(json(ofOther)["details"]["tagIds"].map { it.asText() }).containsExactly(other)
        assertThat(json(unknown)["details"]["tagIds"].map { it.asText() }).containsExactly(missing)
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withTagsAndExplanation_isNotPendingAndWithoutTagsItIs() {
        // When
        val complete = json(register(body(extra = explanation("x") + tagIds(tagId("Gramática")))))
        val withoutTags = json(register(body(extra = explanation("x")), key = UUID.randomUUID().toString()))
        val withoutExplanation =
            json(register(body(extra = tagIds(tagId("Gramática"))), key = UUID.randomUUID().toString()))

        // Then
        assertThat(complete["pending"].asBoolean()).isFalse()
        assertThat(withoutTags["pending"].asBoolean()).isTrue()
        assertThat(withoutExplanation["pending"].asBoolean()).isTrue()
    }

    @Test
    fun register_repeatingKeyWithTagsInAnotherOrder_respondsOkWithTheSameEntry() {
        // Given
        val grammar = tagId("Gramática")
        val prepositions = tagId("Preposiciones")
        val first = register(body(extra = tagIds(grammar, prepositions)))

        // When
        val second = register(body(extra = tagIds(prepositions, grammar)))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)).isEqualTo(json(first))
    }

    @Test
    fun register_repeatingKeyWithOtherTags_respondsConflict() {
        // Given
        register(body(extra = tagIds(tagId("Gramática"))))

        // When
        val result = register(body(extra = tagIds(tagId("Preposiciones"))))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED")
    }

    @Test
    fun edit_withTags_replacesThem() {
        // Given
        val created = registerEntry(extra = tagIds(tagId("Gramática")))

        // When
        val entry =
            json(edit(created["id"].asText(), """{"tagIds": ["${tagId("Preposiciones")}", "${tagId("Artículos")}"]}"""))

        // Then
        assertThat(tagNames(entry)).containsExactly("Artículos", "Preposiciones")
    }

    @Test
    fun edit_withEmptyTags_removesThemAndTheEntryIsPending() {
        // Given
        val created = registerEntry(extra = explanation("x") + tagIds(tagId("Gramática")))

        // When
        val entry = json(edit(created["id"].asText(), """{"tagIds": []}"""))

        // Then
        assertThat(entry["tags"]).isEmpty()
        assertThat(entry["pending"].asBoolean()).isTrue()
    }

    @Test
    fun edit_withoutTagIdsOrWithNull_keepsTheTags() {
        // Given
        val created = registerEntry(extra = tagIds(tagId("Gramática")))
        val id = created["id"].asText()

        // When
        val withoutField = json(edit(id, """{"correctedText": "I am thirty"}"""))
        val withNull = json(edit(id, """{"tagIds": null}"""))

        // Then
        assertThat(tagNames(withoutField)).containsExactly("Gramática")
        assertThat(tagNames(withNull)).containsExactly("Gramática")
    }

    @Test
    fun edit_withTagsOnAnEntryWithExplanationAndNoTags_completesIt() {
        // Given
        val created = registerEntry(extra = explanation("x"))

        // When
        val entry = json(edit(created["id"].asText(), """{"tagIds": ["${tagId("Gramática")}"]}"""))

        // Then
        assertThat(created["pending"].asBoolean()).isTrue()
        assertThat(entry["pending"].asBoolean()).isFalse()
    }

    @Test
    fun edit_completingOnlyTheExplanationWithoutTags_keepsItPending() {
        // Given
        val created = registerEntry()

        // When
        val entry = json(edit(created["id"].asText(), """{"explanation": "x"}"""))

        // Then
        assertThat(entry["pending"].asBoolean()).isTrue()
    }

    @Test
    fun edit_withTheSameTagsInAnotherOrder_doesNotMoveUpdatedAt() {
        // Given
        val grammar = tagId("Gramática")
        val prepositions = tagId("Preposiciones")
        val created = registerEntry(extra = tagIds(grammar, prepositions))

        // When
        val entry = json(edit(created["id"].asText(), """{"tagIds": ["$prepositions", "$grammar"]}"""))

        // Then
        assertThat(entry["updatedAt"]).isEqualTo(created["updatedAt"])
    }

    @Test
    fun edit_withTagsOfOtherOwner_respondsNotFoundAndChangesNothing() {
        // Given
        val created = registerEntry(extra = tagIds(tagId("Gramática")))
        val id = created["id"].asText()
        val other = insertTagOfOtherOwner()
        val updatedAtBefore = storedEntry(id)["updated_at"]

        // When
        val result = edit(id, """{"correctedText": "I am thirty", "tagIds": ["$other"]}""")

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("TAG_NOT_FOUND")
        assertThat(json(result)["details"]["tagIds"].map { it.asText() }).containsExactly(other)
        val stored = storedEntry(id)
        assertThat(stored["corrected_text"]).isEqualTo("I am 30 years old")
        assertThat(stored["updated_at"]).isEqualTo(updatedAtBefore)
        assertThat(
            this.jdbcTemplate.queryForList(
                "select tag_id::text from lessoner.entry_tag where entry_id = ?::uuid",
                String::class.java,
                id,
            ),
        ).containsExactly(tagId("Gramática"))
    }

    @Test
    fun edit_ofMissingEntryWithUnknownTags_respondsEntryNotFound() {
        // When
        val result = edit(UUID.randomUUID().toString(), """{"tagIds": ["${UUID.randomUUID()}"]}""")

        // Then
        assertThat(result.response.status).isEqualTo(404)
        assertThat(json(result)["code"].asText()).isEqualTo("ENTRY_NOT_FOUND")
    }

    @Test
    fun register_withAPastClass_putsTheEntryInItKeepingTheDateOfRegistration() {
        // Given
        val past = finishedSession()
        val before = Instant.now()

        // When
        val result = register(body(extra = classSession(past)))

        // Then
        assertThat(result.response.status).isEqualTo(201)
        val entry = json(result)
        assertThat(entry["classSessionId"].asText()).isEqualTo(past.toString())
        assertThat(Instant.parse(entry["occurredAt"].asText())).isAfter(before.minusSeconds(1))
        assertThat(entriesOf(past)).containsExactly(entry["id"].asText())
    }

    @Test
    fun register_withNoClassAndNoActiveSession_leavesTheEntryWithoutOne() {
        // Given
        finishedSession()

        // When
        val entry = json(register(body(extra = classSession(null))))

        // Then
        assertThat(entry["classSessionId"].isNull).isTrue()
    }

    @Test
    fun register_withTheActiveClassChosen_putsTheEntryInIt() {
        // Given
        val active = insertSession()

        // When
        val entry = json(register(body(extra = classSession(active))))

        // Then
        assertThat(entry["classSessionId"].asText()).isEqualTo(active.toString())
    }

    @Test
    fun register_withAnotherClassWhileOneIsActive_respondsConflictWithTheActiveSessionAndCreatesNothing() {
        // Given
        val past = finishedSession()
        val active = insertSession()

        // When
        val result = register(body(extra = classSession(past)))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("CLASS_SESSION_ALREADY_ACTIVE")
        assertThat(json(result)["details"]["activeSession"]["id"].asText()).isEqualTo(active.toString())
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withNoClassWhileOneIsActive_respondsConflictAndCreatesNothing() {
        // Given
        insertSession()

        // When
        val result = register(body(extra = classSession(null)))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("CLASS_SESSION_ALREADY_ACTIVE")
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withAClassOfAnotherOwnerOrMissing_respondsNotFoundAndCreatesNothing() {
        // Given
        val ofOther = insertSession(ownerId = UUID.randomUUID().toString(), endedAt = Instant.now().minusSeconds(60))

        // When
        val other = register(body(extra = classSession(ofOther)))
        val missing = register(body(extra = classSession(UUID.randomUUID())))

        // Then
        listOf(other, missing).forEach {
            assertThat(it.response.status).isEqualTo(404)
            assertThat(json(it)["code"].asText()).isEqualTo("CLASS_SESSION_NOT_FOUND")
        }
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_withAMalformedClassSession_respondsBadRequestAndCreatesNothing() {
        // When
        val withoutId = register(body(extra = ",\"classSession\": {}"))
        val notAUuid = register(body(extra = classSession("abc")))

        // Then
        listOf(withoutId, notAUuid).forEach {
            assertThat(it.response.status).isEqualTo(400)
            assertThat(json(it)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        }
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_repeatingKeyAndContentWithTheSamePastClass_respondsOkWithTheSameEntry() {
        // Given
        val past = finishedSession()
        val first = register(body(extra = classSession(past)))

        // When
        val second = register(body(extra = classSession(past)))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)).isEqualTo(json(first))
        assertThat(countRows()).isEqualTo(1)
    }

    @Test
    fun register_repeatingKeyAndContentWithAnotherClass_respondsConflictKeyReused() {
        // Given
        register(body(extra = classSession(finishedSession())))

        // When
        val result = register(body(extra = classSession(finishedSession())))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED")
    }

    @Test
    fun register_repeatingTheRequestAfterAClassStarted_respondsOkWithTheOriginalEntry() {
        // Given
        val past = finishedSession()
        val first = register(body(extra = classSession(past)))
        insertSession()

        // When
        val second = register(body(extra = classSession(past)))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)).isEqualTo(json(first))
        assertThat(json(second)["classSessionId"].asText()).isEqualTo(past.toString())
    }

    @Test
    fun edit_withAnotherClass_movesTheEntryKeepingItsDates() {
        // Given
        val from = finishedSession()
        val to = finishedSession()
        val created = registerEntry(extra = classSession(from))

        // When
        val result = edit(created["id"].asText(), """{"classSession": {"id": "$to"}}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val moved = json(result)
        assertThat(moved["classSessionId"].asText()).isEqualTo(to.toString())
        assertThat(moved["occurredAt"]).isEqualTo(created["occurredAt"])
        assertThat(moved["createdAt"]).isEqualTo(created["createdAt"])
        assertThat(Instant.parse(moved["updatedAt"].asText())).isAfter(Instant.parse(created["updatedAt"].asText()))
        assertThat(entriesOf(to)).containsExactly(created["id"].asText())
        assertThat(entriesOf(from)).isEmpty()
    }

    @Test
    fun edit_withNullClass_takesTheEntryOutOfItsClass() {
        // Given
        val from = finishedSession()
        val created = registerEntry(extra = classSession(from))

        // When
        val moved = json(edit(created["id"].asText(), """{"classSession": {"id": null}}"""))

        // Then
        assertThat(moved["classSessionId"].isNull).isTrue()
        assertThat(entriesOf(from)).isEmpty()
    }

    @Test
    fun edit_withAClassOnAnEntryWithoutOne_assignsIt() {
        // Given
        val created = registerEntry()
        val past = finishedSession()

        // When
        val moved = json(edit(created["id"].asText(), """{"classSession": {"id": "$past"}}"""))

        // Then
        assertThat(moved["classSessionId"].asText()).isEqualTo(past.toString())
        assertThat(entriesOf(past)).containsExactly(created["id"].asText())
    }

    @Test
    fun edit_withTheClassItAlreadyHas_doesNotMoveUpdatedAt() {
        // Given
        val past = finishedSession()
        val created = registerEntry(extra = classSession(past))

        // When
        val same = json(edit(created["id"].asText(), """{"classSession": {"id": "$past"}}"""))

        // Then
        assertThat(same).isEqualTo(created)
    }

    @Test
    fun edit_withoutClassSession_keepsTheClass() {
        // Given
        val past = finishedSession()
        val created = registerEntry(extra = classSession(past))

        // When
        val edited = json(edit(created["id"].asText(), """{"explanation": "Age goes with to be"}"""))

        // Then
        assertThat(edited["classSessionId"].asText()).isEqualTo(past.toString())
    }

    @Test
    fun edit_withAClassOfAnotherOwnerAndOtherFields_respondsNotFoundAndChangesNothing() {
        // Given
        val past = finishedSession()
        val created = registerEntry(extra = classSession(past))
        val ofOther = insertSession(ownerId = UUID.randomUUID().toString(), endedAt = Instant.now().minusSeconds(60))
        val id = created["id"].asText()

        // When
        val other = edit(id, """{"explanation": "changed", "classSession": {"id": "$ofOther"}}""")
        val missing = edit(id, """{"classSession": {"id": "${UUID.randomUUID()}"}}""")

        // Then
        listOf(other, missing).forEach {
            assertThat(it.response.status).isEqualTo(404)
            assertThat(json(it)["code"].asText()).isEqualTo("CLASS_SESSION_NOT_FOUND")
        }
        val stored = storedEntry(id)
        assertThat(stored["explanation"]).isNull()
        assertThat(stored["class_session_id"]).isEqualTo(past)
    }

    @Test
    fun edit_withAMalformedClassSession_respondsBadRequestAndChangesNothing() {
        // Given
        val created = registerEntry()
        val id = created["id"].asText()

        // When
        val withoutId = edit(id, """{"classSession": {}}""")
        val notAUuid = edit(id, """{"classSession": {"id": "abc"}}""")

        // Then
        listOf(withoutId, notAUuid).forEach { assertThat(it.response.status).isEqualTo(400) }
    }

    @Test
    fun edit_changingTheClassWhileOneIsActive_respondsConflictWithTheActiveSessionAndChangesNothing() {
        // Given
        val from = finishedSession()
        val classless = registerEntry()
        val placed = registerEntry(extra = classSession(from))
        val another = finishedSession()
        val active = insertSession()

        // When
        val attempts =
            listOf(
                edit(placed["id"].asText(), """{"classSession": {"id": "$another"}}"""),
                edit(placed["id"].asText(), """{"classSession": {"id": null}}"""),
                edit(classless["id"].asText(), """{"classSession": {"id": "$active"}}"""),
            )

        // Then
        attempts.forEach {
            assertThat(it.response.status).isEqualTo(409)
            assertThat(json(it)["code"].asText()).isEqualTo("CLASS_SESSION_ALREADY_ACTIVE")
            assertThat(json(it)["details"]["activeSession"]["id"].asText()).isEqualTo(active.toString())
        }
        assertThat(storedEntry(placed["id"].asText())["class_session_id"]).isEqualTo(from)
        assertThat(storedEntry(classless["id"].asText())["class_session_id"]).isNull()
    }

    @Test
    fun edit_changingOnlyTheTextWhileOneIsActive_keepsWorking() {
        // Given
        val past = finishedSession()
        val created = registerEntry(extra = classSession(past))
        insertSession()

        // When
        val result = edit(created["id"].asText(), """{"explanation": "Age goes with to be"}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["classSessionId"].asText()).isEqualTo(past.toString())
    }

    @Test
    fun edit_andStartingAClassAtTheSameTime_neverMovesTheEntryOnceTheClassIsInProgress() {
        // Given
        val from = finishedSession()
        val to = finishedSession()
        val created = registerEntry(extra = classSession(from))
        val id = created["id"].asText()
        val pool = Executors.newFixedThreadPool(2)
        val csrfs = List(2) { this.client.newCsrfCookie() }

        // When
        val results =
            try {
                pool
                    .invokeAll(
                        listOf(
                            Callable { edit(id, """{"classSession": {"id": "$to"}}""", csrf = csrfs[0]) },
                            Callable { this.client.post("/api/class-sessions", this.session, "{}", csrf = csrfs[1]) },
                        ),
                    ).map { it.get() }
            } finally {
                pool.shutdown()
            }

        // Then
        val (moved, started) = results
        assertThat(started.response.status).isEqualTo(201)
        when (moved.response.status) {
            200 -> assertThat(storedEntry(id)["class_session_id"]).isEqualTo(to)
            409 -> {
                assertThat(json(moved)["code"].asText()).isEqualTo("CLASS_SESSION_ALREADY_ACTIVE")
                assertThat(storedEntry(id)["class_session_id"]).isEqualTo(from)
            }
            else -> throw AssertionError("Unexpected status ${moved.response.status}")
        }
    }

    private fun type(type: String?) = ",\"type\": ${type?.let { "\"$it\"" } ?: "null"}"

    @Test
    fun register_withImprovementType_createsAPendingImprovement() {
        // When
        val result =
            register(
                body(
                    original = "It is expected that the guys will come this afternoon",
                    corrected = "The guys are expected to come this afternoon",
                    extra = type("IMPROVEMENT"),
                ),
            )

        // Then
        assertThat(result.response.status).isEqualTo(201)
        assertThat(json(result)["type"].asText()).isEqualTo("IMPROVEMENT")
        assertThat(json(result)["pending"].asBoolean()).isTrue()
        assertThat(storedEntry(json(result)["id"].asText())["type"]).isEqualTo("IMPROVEMENT")
    }

    @Test
    fun register_withoutOrWithNullType_createsAnError() {
        // When
        val without = register(body())
        val explicit = register(body(extra = type(null)), key = UUID.randomUUID().toString())

        // Then
        assertThat(json(without)["type"].asText()).isEqualTo("ERROR")
        assertThat(json(explicit)["type"].asText()).isEqualTo("ERROR")
    }

    @Test
    fun register_withUnknownType_respondsBadRequestOnTypeAndCreatesNothing() {
        // When
        val result = register(body(extra = type("TYPO")))

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["code"].asText()).isEqualTo("VALIDATION_ERROR")
        assertThat(json(result)["errors"].map { it["field"].asText() }).contains("type")
        assertThat(countRows()).isZero()
    }

    @Test
    fun register_improvementWithBlankCorrectedText_respondsBadRequestOnCorrectedText() {
        // When
        val result = register(body(corrected = " ", extra = type("IMPROVEMENT")))

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["errors"].map { it["field"].asText() }).contains("correctedText")
    }

    @Test
    fun register_repeatingKeyWithTheSameImprovement_respondsOkWithTheSameEntry() {
        // Given
        val first = register(body(extra = type("IMPROVEMENT")))

        // When
        val second = register(body(extra = type("IMPROVEMENT")))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)["id"]).isEqualTo(json(first)["id"])
    }

    @Test
    fun register_repeatingKeyWithAnotherType_respondsConflictAndKeepsTheError() {
        // Given
        val first = register(body())

        // When
        val result = register(body(extra = type("IMPROVEMENT")))

        // Then
        assertThat(result.response.status).isEqualTo(409)
        assertThat(json(result)["code"].asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED")
        assertThat(storedEntry(json(first)["id"].asText())["type"]).isEqualTo("ERROR")
    }

    @Test
    fun register_repeatingAnImplicitErrorWithExplicitErrorType_respondsOkWithTheSameEntry() {
        // Given
        val first = register(body())

        // When
        val second = register(body(extra = type("ERROR")))

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)["id"]).isEqualTo(json(first)["id"])
    }

    @Test
    fun register_repeatingAKeyOfAnEntryStoredBeforeTheType_respondsOkWithTheSameEntry() {
        // Given
        val first = register(body())
        this.jdbcTemplate.update(
            "update lessoner.entry set type = 'ERROR' where idempotency_key = ?::uuid",
            this.key,
        )

        // When
        val second = register(body())

        // Then
        assertThat(second.response.status).isEqualTo(200)
        assertThat(json(second)["id"]).isEqualTo(json(first)["id"])
    }

    @Test
    fun edit_withTypeOnly_changesTheTypeAndUpdatedAtAndNothingElse() {
        // Given
        val created = registerEntry(extra = explanation("Age goes with to be"))

        // When
        val result = edit(created["id"].asText(), """{"type": "IMPROVEMENT"}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        val entry = json(result)
        assertThat(entry["type"].asText()).isEqualTo("IMPROVEMENT")
        assertThat(entry["originalText"]).isEqualTo(created["originalText"])
        assertThat(entry["correctedText"]).isEqualTo(created["correctedText"])
        assertThat(entry["explanation"]).isEqualTo(created["explanation"])
        assertThat(entry["occurredAt"]).isEqualTo(created["occurredAt"])
        assertThat(Instant.parse(entry["updatedAt"].asText())).isAfter(Instant.parse(created["updatedAt"].asText()))
    }

    @Test
    fun edit_withTheSameType_keepsUpdatedAt() {
        // Given
        val created = registerEntry()

        // When
        val result = edit(created["id"].asText(), """{"type": "ERROR"}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["updatedAt"]).isEqualTo(created["updatedAt"])
    }

    @Test
    fun edit_anotherFieldOfAnImprovement_keepsTheType() {
        // Given
        val created = registerEntry(extra = type("IMPROVEMENT"))

        // When
        val result = edit(created["id"].asText(), """{"correctedText": "I am thirty"}""")

        // Then
        assertThat(json(result)["type"].asText()).isEqualTo("IMPROVEMENT")
    }

    @Test
    fun edit_withUnknownType_respondsBadRequestOnTypeAndChangesNothing() {
        // Given
        val created = registerEntry()

        // When
        val result = edit(created["id"].asText(), """{"type": "TYPO"}""")

        // Then
        assertThat(result.response.status).isEqualTo(400)
        assertThat(json(result)["errors"].map { it["field"].asText() }).contains("type")
        assertThat(storedEntry(created["id"].asText())["type"]).isEqualTo("ERROR")
    }

    @Test
    fun edit_theTypeWhileAClassIsInProgress_changesItAndKeepsTheClass() {
        // Given
        val past = finishedSession()
        val created = registerEntry(extra = classSession(past))
        insertSession()

        // When
        val result = edit(created["id"].asText(), """{"type": "IMPROVEMENT"}""")

        // Then
        assertThat(result.response.status).isEqualTo(200)
        assertThat(json(result)["type"].asText()).isEqualTo("IMPROVEMENT")
        assertThat(json(result)["classSessionId"].asText()).isEqualTo(past.toString())
    }

    @Test
    fun get_anEntryStoredBeforeTheType_isAnError() {
        // Given
        val id = insertEntryOfOtherOwner()

        // Then
        assertThat(storedEntry(id)["type"]).isEqualTo("ERROR")
    }
}
