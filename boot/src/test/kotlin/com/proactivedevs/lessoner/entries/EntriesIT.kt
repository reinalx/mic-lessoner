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
    fun register_withClassSessionIdInTheBody_ignoresItAndUsesTheActiveOne() {
        // Given
        val finished = insertSession(endedAt = Instant.now().minusSeconds(60))
        val active = insertSession()

        // When
        val entry = json(register(body(extra = ",\"classSessionId\": \"$finished\"")))

        // Then
        assertThat(entry["classSessionId"].asText()).isEqualTo(active.toString())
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
}
