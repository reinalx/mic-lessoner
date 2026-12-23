package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apirest.errors.GlobalExceptionHandler
import com.proactivedevs.lessoner.apirest.tags.TagRestMapperImpl
import com.proactivedevs.lessoner.application.ports.input.commands.deleteentry.DeleteEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.deleteentry.DeleteEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisteredEntry
import com.proactivedevs.lessoner.application.ports.input.commands.restoreentry.RestoreEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.restoreentry.RestoreEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries.CountPendingEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries.CountPendingEntriesUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getentry.GetEntryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getentry.GetEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listentries.ListEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listentries.ListEntriesUseCase
import com.proactivedevs.lessoner.application.ports.output.entry.ClassSessionFilter
import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.readmodels.entry.EntryDetail
import com.proactivedevs.lessoner.application.readmodels.entry.EntryHighlight
import com.proactivedevs.lessoner.application.readmodels.entry.ListedEntry
import com.proactivedevs.lessoner.application.readmodels.entry.TagHighlight
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.entry.search.TextRange
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MockMvcResultMatchersDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@WebMvcTest(controllers = [EntriesController::class])
@Import(EntryRestMapperImpl::class, TagRestMapperImpl::class, EntriesControllerTest.UseCases::class)
class EntriesControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var registerEntryUseCase: RegisterEntryUseCase

    @Autowired
    private lateinit var editEntryUseCase: EditEntryUseCase

    @Autowired
    private lateinit var deleteEntryUseCase: DeleteEntryUseCase

    @Autowired
    private lateinit var restoreEntryUseCase: RestoreEntryUseCase

    @Autowired
    private lateinit var getEntryUseCase: GetEntryUseCase

    @Autowired
    private lateinit var listEntriesUseCase: ListEntriesUseCase

    @Autowired
    private lateinit var countPendingEntriesUseCase: CountPendingEntriesUseCase

    private val key = UUID.randomUUID()

    @BeforeEach
    fun resetMocks() {
        clearMocks(
            this.registerEntryUseCase,
            this.editEntryUseCase,
            this.deleteEntryUseCase,
            this.restoreEntryUseCase,
            this.getEntryUseCase,
            this.listEntriesUseCase,
            this.countPendingEntriesUseCase,
        )
    }

    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:15:30.123456Z")
    private val grammar = Tag.create(owner, TagName.of("Gramática"), now)

    private fun entry(
        explanation: Explanation? = null,
        vararg tags: Tag,
        type: EntryType = EntryType.ERROR,
    ) = TaggedEntry(
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            explanation,
            tags.map { it.id }.toSet(),
            null,
            now,
            type = type,
        ),
        tags.toList(),
    )

    private fun register(
        body: String,
        header: String? = this.key.toString(),
    ) = this.mockMvc.post("/api/entries") {
        contentType = MediaType.APPLICATION_JSON
        content = body
        header?.let { header("Idempotency-Key", it) }
    }

    private fun validBody(extra: String = "") =
        """{"originalText": "I have 30 years", "correctedText": "I am 30 years old"$extra}"""

    private fun MockMvcResultMatchersDsl.validationError(field: String) {
        status { isBadRequest() }
        jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
        jsonPath("$.errors[?(@.field == '$field')]") { exists() }
    }

    @Test
    fun registerEntry_withNewKey_respondsCreatedWithTheEntry() {
        // Given
        val entry = entry()
        every { registerEntryUseCase.execute(any()) } returns RegisteredEntry(entry, replayed = false)

        // When / Then
        register(validBody()).andExpect {
            status { isCreated() }
            jsonPath("$.id") {
                value(
                    entry.entry.id.value
                        .toString(),
                )
            }
            jsonPath("$.originalText") { value("I have 30 years") }
            jsonPath("$.explanation") { value(null) }
            jsonPath("$.type") { value("ERROR") }
            jsonPath("$.pending") { value(true) }
            jsonPath("$.tags") { isEmpty() }
            jsonPath("$.classSessionId") { value(null) }
            jsonPath("$.occurredAt") { value("2026-10-14T10:15:30.123456Z") }
        }
        verify {
            registerEntryUseCase.execute(
                RegisterEntryCommand(IdempotencyKey(key), "I have 30 years", "I am 30 years old", null),
            )
        }
    }

    @Test
    fun registerEntry_withTagIds_passesThemToTheCommandAndRespondsWithTheTags() {
        // Given
        val entry = entry(Explanation.of("x"), grammar)
        every { registerEntryUseCase.execute(any()) } returns RegisteredEntry(entry, replayed = false)

        // When / Then
        register(validBody(""","tagIds": ["${grammar.id.value}"]""")).andExpect {
            status { isCreated() }
            jsonPath("$.tags.length()") { value(1) }
            jsonPath("$.tags[0].id") { value(grammar.id.value.toString()) }
            jsonPath("$.tags[0].name") { value("Gramática") }
            jsonPath("$.tags[0].color") { doesNotExist() }
            jsonPath("$.pending") { value(false) }
        }
        verify {
            registerEntryUseCase.execute(
                RegisterEntryCommand(
                    IdempotencyKey(key),
                    "I have 30 years",
                    "I am 30 years old",
                    null,
                    setOf(grammar.id.value),
                ),
            )
        }
    }

    @Test
    fun registerEntry_withUnknownTags_respondsNotFoundWithTheirIds() {
        // Given
        val missing = UUID.randomUUID().toString()
        every { registerEntryUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.TAG_NOT_FOUND, mapOf("tagIds" to listOf(missing)))

        // When / Then
        register(validBody(""","tagIds": ["$missing"]""")).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("TAG_NOT_FOUND") }
            jsonPath("$.details.tagIds[0]") { value(missing) }
        }
    }

    @Test
    fun registerEntry_withTagIdsThatAreNotUuids_respondsBadRequest() {
        register(validBody(""","tagIds": ["abc"]""")).andExpect { status { isBadRequest() } }
        verify(exactly = 0) { registerEntryUseCase.execute(any()) }
    }

    @Test
    fun registerEntry_withReplayedEntry_respondsOkWithExplanation() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns
            RegisteredEntry(entry(Explanation.of("Age goes with to be"), grammar), replayed = true)

        // When / Then
        register(validBody()).andExpect {
            status { isOk() }
            jsonPath("$.explanation") { value("Age goes with to be") }
            jsonPath("$.pending") { value(false) }
        }
    }

    @Test
    fun registerEntry_withBlankTexts_respondsBadRequestListingBothFields() {
        register("""{"originalText": "  ", "correctedText": ""}""").andExpect {
            validationError("originalText")
            validationError("correctedText")
        }
        verify(exactly = 0) { registerEntryUseCase.execute(any()) }
    }

    @Test
    fun registerEntry_withTooLongExplanation_respondsBadRequest() {
        register(validBody(""","explanation": "${"a".repeat(2001)}"""")).andExpect { validationError("explanation") }
    }

    @Test
    fun registerEntry_withoutKey_respondsBadRequestNamingTheHeader() {
        register(validBody(), header = null).andExpect { validationError("Idempotency-Key") }
    }

    @Test
    fun registerEntry_withKeyThatIsNotAUuid_respondsBadRequestNamingTheHeader() {
        register(validBody(), header = "abc").andExpect { validationError("Idempotency-Key") }
    }

    @Test
    fun registerEntry_withReusedKey_respondsConflict() {
        every { registerEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.IDEMPOTENCY_KEY_REUSED)

        register(validBody()).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("IDEMPOTENCY_KEY_REUSED") }
        }
    }

    private fun edit(
        body: String,
        id: String = UUID.randomUUID().toString(),
    ) = this.mockMvc.patch("/api/entries/$id") {
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    @Test
    fun editEntry_withValidBody_respondsOkWithTheEntry() {
        // Given
        val entry = entry(Explanation.of("Age goes with to be"), grammar)
        every { editEntryUseCase.execute(any()) } returns entry

        // When / Then
        edit(
            """{"explanation": "Age goes with to be"}""",
            entry.entry.id.value
                .toString(),
        ).andExpect {
            status { isOk() }
            jsonPath("$.id") {
                value(
                    entry.entry.id.value
                        .toString(),
                )
            }
            jsonPath("$.explanation") { value("Age goes with to be") }
            jsonPath("$.pending") { value(false) }
        }
        verify {
            editEntryUseCase.execute(EditEntryCommand(entry.entry.id.value, null, null, "Age goes with to be"))
        }
    }

    @Test
    fun editEntry_withEmptyBody_reachesTheUseCaseWithoutChanges() {
        // Given
        val entry = entry()
        every { editEntryUseCase.execute(any()) } returns entry

        // When / Then
        edit(
            "{}",
            entry.entry.id.value
                .toString(),
        ).andExpect { status { isOk() } }
        verify { editEntryUseCase.execute(EditEntryCommand(entry.entry.id.value, null, null, null)) }
    }

    @Test
    fun editEntry_withTagIds_passesThemToTheCommand() {
        // Given
        val entry = entry(Explanation.of("x"), grammar)
        every { editEntryUseCase.execute(any()) } returns entry

        // When / Then
        edit(
            """{"tagIds": ["${grammar.id.value}"]}""",
            entry.entry.id.value
                .toString(),
        ).andExpect {
            status { isOk() }
            jsonPath("$.tags[0].name") { value("Gramática") }
        }
        verify {
            editEntryUseCase.execute(EditEntryCommand(entry.entry.id.value, null, null, null, setOf(grammar.id.value)))
        }
    }

    @Test
    fun editEntry_withEmptyTagIds_passesAnEmptySetToRemoveThemAll() {
        // Given
        val entry = entry(Explanation.of("x"))
        every { editEntryUseCase.execute(any()) } returns entry

        // When / Then
        edit(
            """{"tagIds": []}""",
            entry.entry.id.value
                .toString(),
        ).andExpect { status { isOk() } }
        verify { editEntryUseCase.execute(EditEntryCommand(entry.entry.id.value, null, null, null, emptySet())) }
    }

    @Test
    fun editEntry_withNullTagIds_keepsTheTags() {
        // Given
        val entry = entry()
        every { editEntryUseCase.execute(any()) } returns entry

        // When / Then
        edit(
            """{"tagIds": null}""",
            entry.entry.id.value
                .toString(),
        ).andExpect { status { isOk() } }
        verify { editEntryUseCase.execute(EditEntryCommand(entry.entry.id.value, null, null, null, null)) }
    }

    @Test
    fun editEntry_withUnknownTags_respondsNotFoundWithTagNotFound() {
        // Given
        every { editEntryUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.TAG_NOT_FOUND, mapOf("tagIds" to listOf("x")))

        // When / Then
        edit("""{"tagIds": ["${UUID.randomUUID()}"]}""").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("TAG_NOT_FOUND") }
        }
    }

    @Test
    fun editEntry_withInvalidFields_respondsBadRequestForEachOne() {
        edit(
            """{"originalText": "${"a".repeat(501)}", "correctedText": "   ", "explanation": "${"b".repeat(2001)}"}""",
        ).andExpect {
            validationError("originalText")
            validationError("correctedText")
            validationError("explanation")
        }
        verify(exactly = 0) { editEntryUseCase.execute(any()) }
    }

    @Test
    fun editEntry_withUnknownEntry_respondsNotFound() {
        // Given
        every { editEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.ENTRY_NOT_FOUND)

        // When / Then
        edit("{}").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("ENTRY_NOT_FOUND") }
        }
    }

    @Test
    fun editEntry_withIdThatIsNotAUuid_respondsBadRequestOnId() {
        edit("{}", "abc").andExpect { validationError("id") }
        verify(exactly = 0) { editEntryUseCase.execute(any()) }
    }

    private fun delete(id: String = UUID.randomUUID().toString()) = this.mockMvc.delete("/api/entries/$id")

    private fun restore(id: String = UUID.randomUUID().toString()) = this.mockMvc.post("/api/entries/$id/restore")

    @Test
    fun deleteEntry_withOwnEntry_respondsNoContentWithoutBody() {
        // Given
        val id = UUID.randomUUID()
        every { deleteEntryUseCase.execute(DeleteEntryCommand(id)) } just runs

        // When / Then
        delete(id.toString()).andExpect {
            status { isNoContent() }
            content { string("") }
        }
        verify { deleteEntryUseCase.execute(DeleteEntryCommand(id)) }
    }

    @Test
    fun deleteEntry_withMissingEntry_respondsNotFound() {
        // Given
        every { deleteEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.ENTRY_NOT_FOUND)

        // When / Then
        delete().andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("ENTRY_NOT_FOUND") }
        }
    }

    @Test
    fun deleteEntry_withIdThatIsNotAUuid_respondsBadRequestOnId() {
        delete("abc").andExpect { validationError("id") }
        verify(exactly = 0) { deleteEntryUseCase.execute(any()) }
    }

    @Test
    fun restoreEntry_withDeletedEntry_respondsOkWithTheEntry() {
        // Given
        val entry = entry(Explanation.of("Age goes with to be"), grammar)
        val id = entry.entry.id.value
        every { restoreEntryUseCase.execute(RestoreEntryCommand(id)) } returns entry

        // When / Then
        restore(id.toString()).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(id.toString()) }
            jsonPath("$.explanation") { value("Age goes with to be") }
            jsonPath("$.tags[0].name") { value("Gramática") }
            jsonPath("$.pending") { value(false) }
        }
    }

    @Test
    fun restoreEntry_withMissingEntry_respondsNotFound() {
        // Given
        every { restoreEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.ENTRY_NOT_FOUND)

        // When / Then
        restore().andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("ENTRY_NOT_FOUND") }
        }
    }

    @Test
    fun restoreEntry_withIdThatIsNotAUuid_respondsBadRequestOnId() {
        restore("abc").andExpect { validationError("id") }
        verify(exactly = 0) { restoreEntryUseCase.execute(any()) }
    }

    private val classSessionId = ClassSessionId.new()

    private val activeSessionDetails =
        mapOf("activeSession" to mapOf("id" to classSessionId.value, "title" to "Clase con Sarah"))

    @Test
    fun registerEntry_withoutClassSession_reachesTheUseCaseAsUnspecified() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns RegisteredEntry(entry(), replayed = false)

        // When
        register(validBody()).andExpect { status { isCreated() } }

        // Then
        verify { registerEntryUseCase.execute(match { it.classSession == ClassSessionRequest.Unspecified }) }
    }

    @Test
    fun registerEntry_withNullClassSessionId_reachesTheUseCaseAsNoClass() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns RegisteredEntry(entry(), replayed = false)

        // When
        register(validBody(""","classSession": {"id": null}""")).andExpect { status { isCreated() } }

        // Then
        verify { registerEntryUseCase.execute(match { it.classSession == ClassSessionRequest.NoClass }) }
    }

    @Test
    fun registerEntry_withClassSessionId_reachesTheUseCaseAsThatClass() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns RegisteredEntry(entry(), replayed = false)

        // When
        register(validBody(""","classSession": {"id": "${classSessionId.value}"}""")).andExpect {
            status { isCreated() }
        }

        // Then
        verify {
            registerEntryUseCase.execute(match { it.classSession == ClassSessionRequest.Of(classSessionId) })
        }
    }

    @Test
    fun registerEntry_withClassSessionWithoutId_respondsBadRequest() {
        register(validBody(""","classSession": {}""")).andExpect { status { isBadRequest() } }

        verify(exactly = 0) { registerEntryUseCase.execute(any()) }
    }

    @Test
    fun registerEntry_withClassSessionIdThatIsNotAUuid_respondsBadRequest() {
        register(validBody(""","classSession": {"id": "abc"}""")).andExpect { status { isBadRequest() } }

        verify(exactly = 0) { registerEntryUseCase.execute(any()) }
    }

    @Test
    fun registerEntry_withAnotherClassWhileOneIsActive_respondsConflictWithTheActiveSession() {
        // Given
        every { registerEntryUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE, activeSessionDetails)

        // When / Then
        register(validBody(""","classSession": {"id": null}""")).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("CLASS_SESSION_ALREADY_ACTIVE") }
            jsonPath("$.details.activeSession.id") { value(classSessionId.value.toString()) }
            jsonPath("$.details.activeSession.title") { value("Clase con Sarah") }
        }
    }

    @Test
    fun registerEntry_withUnknownClass_respondsNotFoundWithClassSessionNotFound() {
        // Given
        every { registerEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.CLASS_SESSION_NOT_FOUND)

        // When / Then
        register(validBody(""","classSession": {"id": "${classSessionId.value}"}""")).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("CLASS_SESSION_NOT_FOUND") }
        }
    }

    @Test
    fun editEntry_withoutClassSession_reachesTheUseCaseAsUnspecified() {
        // Given
        every { editEntryUseCase.execute(any()) } returns entry()

        // When
        edit("{}").andExpect { status { isOk() } }

        // Then
        verify { editEntryUseCase.execute(match { it.classSession == ClassSessionRequest.Unspecified }) }
    }

    @Test
    fun editEntry_withNullClassSessionId_reachesTheUseCaseAsNoClass() {
        // Given
        every { editEntryUseCase.execute(any()) } returns entry()

        // When
        edit("""{"classSession": {"id": null}}""").andExpect { status { isOk() } }

        // Then
        verify { editEntryUseCase.execute(match { it.classSession == ClassSessionRequest.NoClass }) }
    }

    @Test
    fun editEntry_withClassSessionId_reachesTheUseCaseAsThatClass() {
        // Given
        every { editEntryUseCase.execute(any()) } returns entry()

        // When
        edit("""{"classSession": {"id": "${classSessionId.value}"}}""").andExpect { status { isOk() } }

        // Then
        verify { editEntryUseCase.execute(match { it.classSession == ClassSessionRequest.Of(classSessionId) }) }
    }

    @Test
    fun editEntry_withMalformedClassSession_respondsBadRequest() {
        edit("""{"classSession": {}}""").andExpect { status { isBadRequest() } }
        edit("""{"classSession": {"id": "abc"}}""").andExpect { status { isBadRequest() } }

        verify(exactly = 0) { editEntryUseCase.execute(any()) }
    }

    @Test
    fun editEntry_withAClassSessionInProgress_respondsConflictWithTheActiveSession() {
        // Given
        every { editEntryUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE, activeSessionDetails)

        // When / Then
        edit("""{"classSession": {"id": null}}""").andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("CLASS_SESSION_ALREADY_ACTIVE") }
            jsonPath("$.details.activeSession.id") { value(classSessionId.value.toString()) }
        }
    }

    @Test
    fun editEntry_withUnknownClass_respondsNotFoundWithClassSessionNotFound() {
        // Given
        every { editEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.CLASS_SESSION_NOT_FOUND)

        // When / Then
        edit("""{"classSession": {"id": "${classSessionId.value}"}}""").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("CLASS_SESSION_NOT_FOUND") }
        }
    }

    @Test
    fun registerEntry_withImprovementType_passesItToTheCommandAndRespondsWithIt() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns
            RegisteredEntry(entry(type = EntryType.IMPROVEMENT), replayed = false)

        // When / Then
        register(validBody(""","type": "IMPROVEMENT"""")).andExpect {
            status { isCreated() }
            jsonPath("$.type") { value("IMPROVEMENT") }
        }
        verify { registerEntryUseCase.execute(match { it.type == EntryType.IMPROVEMENT }) }
    }

    @Test
    fun registerEntry_withoutOrWithNullType_reachesTheUseCaseAsError() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns RegisteredEntry(entry(), replayed = false)

        // When
        register(validBody()).andExpect { status { isCreated() } }
        register(validBody(""","type": null""")).andExpect { status { isCreated() } }

        // Then
        verify(exactly = 2) { registerEntryUseCase.execute(match { it.type == EntryType.ERROR }) }
    }

    @Test
    fun registerEntry_withUnknownType_respondsBadRequestOnType() {
        register(validBody(""","type": "TYPO"""")).andExpect { validationError("type") }
        verify(exactly = 0) { registerEntryUseCase.execute(any()) }
    }

    @Test
    fun editEntry_withType_passesItToTheCommandAndRespondsWithIt() {
        // Given
        val entry = entry(type = EntryType.IMPROVEMENT)
        every { editEntryUseCase.execute(any()) } returns entry

        // When / Then
        edit(
            """{"type": "IMPROVEMENT"}""",
            entry.entry.id.value
                .toString(),
        ).andExpect {
            status { isOk() }
            jsonPath("$.type") { value("IMPROVEMENT") }
        }
        verify { editEntryUseCase.execute(match { it.type == EntryType.IMPROVEMENT }) }
    }

    @Test
    fun editEntry_withoutOrWithNullType_keepsTheType() {
        // Given
        val entry = entry()
        every { editEntryUseCase.execute(any()) } returns entry
        val id =
            entry.entry.id.value
                .toString()

        // When
        edit("{}", id).andExpect { status { isOk() } }
        edit("""{"type": null}""", id).andExpect { status { isOk() } }

        // Then
        verify(exactly = 2) { editEntryUseCase.execute(match { it.type == null }) }
    }

    @Test
    fun editEntry_withUnknownType_respondsBadRequestOnType() {
        edit("""{"type": "TYPO"}""").andExpect { validationError("type") }
        verify(exactly = 0) { editEntryUseCase.execute(any()) }
    }

    @Test
    fun getEntry_withClass_respondsOkWithTheEntryAndItsClass() {
        // Given
        val session =
            ClassSession(
                ClassSessionId.new(),
                owner,
                null,
                null,
                Instant.parse("2026-11-21T18:00:00Z"),
                Instant.parse("2026-11-21T19:00:00Z"),
            )
        val tagged = entry(Explanation.of("Use to be"), grammar)
        val review =
            MemoryState
                .reviewed(
                    ReviewLevel(2),
                    false,
                    Instant.parse("2026-12-01T10:00:00Z"),
                ).copy(lapses = 1, hits = 3)
        every { getEntryUseCase.execute(any()) } returns EntryDetail(tagged, session, review)

        // When / Then
        this.mockMvc.get("/api/entries/${tagged.entry.id.value}").andExpect {
            status { isOk() }
            jsonPath("$.entry.id") {
                value(
                    tagged.entry.id.value
                        .toString(),
                )
            }
            jsonPath("$.entry.explanation") { value("Use to be") }
            jsonPath("$.entry.tags[0].name") { value("Gramática") }
            jsonPath("$.classSession.id") { value(session.id.value.toString()) }
            jsonPath("$.classSession.title") { value(null) }
            jsonPath("$.classSession.note") { value(null) }
            jsonPath("$.classSession.startedAt") { value("2026-11-21T18:00:00Z") }
            jsonPath("$.classSession.endedAt") { value("2026-11-21T19:00:00Z") }
            jsonPath("$.review.level") { value(2) }
            jsonPath("$.review.mastered") { value(false) }
            jsonPath("$.review.dueAt") { value("2026-12-04T10:00:00Z") }
            content { string(containsString("\"masteredAt\":null")) }
            jsonPath("$.review.correctAnswers") { value(3) }
            jsonPath("$.review.wrongAnswers") { value(1) }
        }
        verify { getEntryUseCase.execute(GetEntryQuery(tagged.entry.id.value)) }
    }

    @Test
    fun getEntry_withoutClass_respondsOkWithNullClassSession() {
        // Given
        val tagged = entry()
        every { getEntryUseCase.execute(any()) } returns EntryDetail(tagged, null, null)

        // When / Then
        this.mockMvc.get("/api/entries/${tagged.entry.id.value}").andExpect {
            status { isOk() }
            jsonPath("$.entry.pending") { value(true) }
            jsonPath("$.classSession") { value(null) }
            content { string(containsString("\"review\":null")) }
        }
    }

    @Test
    fun getEntry_withUnknownEntry_respondsNotFound() {
        // Given
        every { getEntryUseCase.execute(any()) } throws FunctionalException(ErrorCode.ENTRY_NOT_FOUND)

        // When / Then
        this.mockMvc.get("/api/entries/${UUID.randomUUID()}").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(ErrorCode.ENTRY_NOT_FOUND.code) }
        }
    }

    @Test
    fun getEntry_withIdThatIsNotAUuid_respondsBadRequestOnId() {
        this.mockMvc.get("/api/entries/abc").andExpect { validationError("id") }
        verify(exactly = 0) { getEntryUseCase.execute(any()) }
    }

    @Test
    fun listEntries_withoutParameters_asksTheFirstPageOf20AndRespondsTheEntriesWithPaging() {
        // Given
        val entry = entry(Explanation.of("Use to be"), grammar)
        every { listEntriesUseCase.execute(any()) } returns
            SearchResult(
                listOf(entry, entry()).map { ListedEntry(it, null) },
                totalElements = 22,
                totalPages = 2,
                page = 0,
                size = 20,
            )

        // When / Then
        this.mockMvc.get("/api/entries").andExpect {
            status { isOk() }
            jsonPath("$.items.length()") { value(2) }
            jsonPath("$.items[0].id") {
                value(
                    entry.entry.id.value
                        .toString(),
                )
            }
            jsonPath("$.items[0].pending") { value(false) }
            jsonPath("$.items[0].tags[0].name") { value("Gramática") }
            jsonPath("$.items[0].classSessionId") { value(null) }
            jsonPath("$.items[1].pending") { value(true) }
            jsonPath("$.page") { value(0) }
            jsonPath("$.size") { value(20) }
            jsonPath("$.totalElements") { value(22) }
            jsonPath("$.totalPages") { value(2) }
            content { string(not(containsString("highlights"))) }
        }
        verify { listEntriesUseCase.execute(ListEntriesQuery(EntryFilters(), page = 0, size = 20)) }
    }

    @Test
    fun listEntries_withSearch_passesItNormalizedAndRespondsTheHighlightsInTheOrderOfTheItems() {
        // Given
        val first = entry(Explanation.of("Use to be"), grammar)
        val second = entry()
        val tagHighlight = TagHighlight(grammar.id, listOf(TextRange(0, 4)))
        val highlights =
            listOf(
                EntryHighlight(first.entry.id, listOf(TextRange(2, 6)), emptyList(), emptyList(), listOf(tagHighlight)),
                EntryHighlight(second.entry.id, emptyList(), listOf(TextRange(0, 1)), emptyList(), emptyList()),
            )
        every { listEntriesUseCase.execute(any()) } returns
            SearchResult(
                listOf(ListedEntry(first, highlights[0]), ListedEntry(second, highlights[1])),
                totalElements = 2,
                totalPages = 1,
                page = 0,
                size = 20,
            )

        // When / Then
        this.mockMvc.get("/api/entries?q=  expected   to  &pending=true").andExpect {
            status { isOk() }
            jsonPath("$.highlights.length()") { value(2) }
            jsonPath("$.highlights[0].entryId") {
                value(
                    first.entry.id.value
                        .toString(),
                )
            }
            jsonPath("$.highlights[0].originalText[0].start") { value(2) }
            jsonPath("$.highlights[0].originalText[0].end") { value(6) }
            jsonPath("$.highlights[0].correctedText") { isEmpty() }
            jsonPath("$.highlights[0].tags[0].tagId") { value(grammar.id.value.toString()) }
            jsonPath("$.highlights[0].tags[0].ranges[0].end") { value(4) }
            jsonPath("$.highlights[1].entryId") {
                value(
                    second.entry.id.value
                        .toString(),
                )
            }
            jsonPath("$.highlights[1].correctedText[0].start") { value(0) }
            jsonPath("$.highlights[1].tags") { isEmpty() }
        }
        listedWith(EntryFilters(pending = true, search = EntrySearch.of("expected to")))
    }

    @Test
    fun listEntries_withSearchWithoutResults_respondsEmptyHighlights() {
        // Given
        givenAnEmptyPage()

        // When / Then
        this.mockMvc.get("/api/entries?q=phrasal verb").andExpect {
            status { isOk() }
            jsonPath("$.items") { isEmpty() }
            jsonPath("$.highlights") { isEmpty() }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["a", "  a  "])
    fun listEntries_withTooShortSearch_respondsBadRequestOnQ(q: String) {
        // When / Then
        this.mockMvc.get("/api/entries") { param("q", q) }.andExpect { validationError("q") }
        verify(exactly = 0) { listEntriesUseCase.execute(any()) }
    }

    @Test
    fun listEntries_withTooLongSearch_respondsBadRequestOnQ() {
        // When / Then
        this.mockMvc.get("/api/entries") { param("q", "a".repeat(101)) }.andExpect { validationError("q") }
        verify(exactly = 0) { listEntriesUseCase.execute(any()) }
    }

    @Test
    fun listEntries_withPageAndSize_passesThemToTheQuery() {
        // Given
        every { listEntriesUseCase.execute(any()) } returns SearchResult(emptyList(), 0, 0, 3, 50)

        // When / Then
        this.mockMvc.get("/api/entries?page=3&size=50").andExpect {
            status { isOk() }
            jsonPath("$.items") { isEmpty() }
        }
        verify { listEntriesUseCase.execute(ListEntriesQuery(EntryFilters(), page = 3, size = 50)) }
    }

    @ParameterizedTest
    @CsvSource("?untagged=true,true", "?untagged=false,false", "'',false")
    fun listEntries_withUntagged_passesItToTheQuery(
        queryString: String,
        expected: Boolean,
    ) {
        // Given
        every { listEntriesUseCase.execute(any()) } returns SearchResult(emptyList(), 0, 0, 0, 20)

        // When / Then
        this.mockMvc.get("/api/entries$queryString").andExpect { status { isOk() } }
        verify { listEntriesUseCase.execute(ListEntriesQuery(EntryFilters(untagged = expected), page = 0, size = 20)) }
    }

    @ParameterizedTest
    @CsvSource("true,true", "false,false")
    fun listEntries_withPending_passesItToTheQuery(
        value: String,
        expected: Boolean,
    ) {
        // Given
        every { listEntriesUseCase.execute(any()) } returns SearchResult(emptyList(), 0, 0, 0, 20)

        // When / Then
        this.mockMvc.get("/api/entries?pending=$value").andExpect { status { isOk() } }
        verify { listEntriesUseCase.execute(ListEntriesQuery(EntryFilters(expected), page = 0, size = 20)) }
    }

    @Test
    fun listEntries_withANonBooleanPending_respondsBadRequest() {
        // When / Then
        this.mockMvc.get("/api/entries?pending=quizas").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value("pending") }
        }
        verify(exactly = 0) { listEntriesUseCase.execute(any()) }
    }

    @Test
    fun countPendingEntries_respondsTheCount() {
        // Given
        every { countPendingEntriesUseCase.execute(CountPendingEntriesQuery) } returns 3

        // When / Then
        this.mockMvc.get("/api/entries/pending/count").andExpect {
            status { isOk() }
            jsonPath("$.count") { value(3) }
        }
    }

    @ParameterizedTest
    @CsvSource("size,0", "size,51", "size,abc", "page,-1", "page,abc")
    fun listEntries_withAPageOrSizeOutOfRange_respondsBadRequestOnThatParameter(
        parameter: String,
        value: String,
    ) {
        // When / Then
        this.mockMvc.get("/api/entries?$parameter=$value").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value(parameter) }
        }
        verify(exactly = 0) { listEntriesUseCase.execute(any()) }
    }

    private fun listedWith(filters: EntryFilters) =
        verify { listEntriesUseCase.execute(ListEntriesQuery(filters, page = 0, size = 20)) }

    private fun givenAnEmptyPage() {
        every { listEntriesUseCase.execute(any()) } returns SearchResult(emptyList(), 0, 0, 0, 20)
    }

    @Test
    fun listEntries_withEveryFilter_passesThemToTheQuery() {
        // Given
        givenAnEmptyPage()
        val tagA = UUID.randomUUID()
        val tagB = UUID.randomUUID()
        val classSession = UUID.randomUUID()

        // When
        this.mockMvc
            .get(
                "/api/entries?pending=true&occurredFrom=2026-10-01&occurredTo=2026-10-31&timeZone=Europe/Madrid" +
                    "&type=IMPROVEMENT&tagId=$tagA&tagId=$tagB&classSession=$classSession",
            ).andExpect { status { isOk() } }

        // Then
        listedWith(
            EntryFilters(
                pending = true,
                period =
                    OccurrencePeriod.of(
                        LocalDate.of(2026, 10, 1),
                        LocalDate.of(2026, 10, 31),
                        ZoneId.of("Europe/Madrid"),
                    ),
                type = EntryType.IMPROVEMENT,
                tagIds = setOf(TagId(tagA), TagId(tagB)),
                classSession = ClassSessionFilter.Of(ClassSessionId(classSession)),
            ),
        )
    }

    @Test
    fun listEntries_withClassSessionNone_asksForEntriesWithoutClass() {
        // Given
        givenAnEmptyPage()

        // When
        this.mockMvc.get("/api/entries?classSession=none").andExpect { status { isOk() } }

        // Then
        listedWith(EntryFilters(classSession = ClassSessionFilter.None))
    }

    @Test
    fun listEntries_withOnlyOneDate_leavesThePeriodOpen() {
        // Given
        givenAnEmptyPage()
        val utc = ZoneId.of("UTC")

        // When
        this.mockMvc.get("/api/entries?occurredFrom=2026-10-01&timeZone=UTC").andExpect { status { isOk() } }
        this.mockMvc.get("/api/entries?occurredTo=2026-10-31&timeZone=UTC").andExpect { status { isOk() } }

        // Then
        listedWith(EntryFilters(period = OccurrencePeriod.of(LocalDate.of(2026, 10, 1), null, utc)))
        listedWith(EntryFilters(period = OccurrencePeriod.of(null, LocalDate.of(2026, 10, 31), utc)))
    }

    @Test
    fun listEntries_withTimeZoneButNoDates_ignoresIt() {
        // Given
        givenAnEmptyPage()

        // When
        this.mockMvc.get("/api/entries?timeZone=Marte/Olympus").andExpect { status { isOk() } }

        // Then
        listedWith(EntryFilters())
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "occurredFrom=2026-10-31&occurredTo=2026-10-01&timeZone=Europe/Madrid|occurredTo",
            "occurredFrom=2026-10-01|timeZone",
            "occurredTo=2026-10-01&timeZone=Marte/Olympus|timeZone",
            "occurredFrom=2026-10-01&timeZone=%2B02:00|timeZone",
            "occurredFrom=2026-13-45&timeZone=Europe/Madrid|occurredFrom",
            "type=TYPO|type",
            "tagId=abc|tagId",
            "classSession=ayer|classSession",
        ],
    )
    fun listEntries_withAnInvalidFilter_respondsBadRequestOnThatParameter(
        query: String,
        field: String,
    ) {
        // When / Then
        this.mockMvc.get("/api/entries?$query").andExpect { validationError(field) }
        verify(exactly = 0) { listEntriesUseCase.execute(any()) }
    }

    @Test
    fun listEntries_withMoreThan50Tags_respondsBadRequest() {
        // Given
        val tags = (1..51).joinToString("&") { "tagId=${UUID.randomUUID()}" }

        // When / Then
        this.mockMvc.get("/api/entries?$tags").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
        }
        verify(exactly = 0) { listEntriesUseCase.execute(any()) }
    }

    @TestConfiguration
    class UseCases {
        @Bean
        fun registerEntryUseCase(): RegisterEntryUseCase = mockk()

        @Bean
        fun editEntryUseCase(): EditEntryUseCase = mockk()

        @Bean
        fun deleteEntryUseCase(): DeleteEntryUseCase = mockk()

        @Bean
        fun restoreEntryUseCase(): RestoreEntryUseCase = mockk()

        @Bean
        fun getEntryUseCase(): GetEntryUseCase = mockk()

        @Bean
        fun listEntriesUseCase(): ListEntriesUseCase = mockk()

        @Bean
        fun countPendingEntriesUseCase(): CountPendingEntriesUseCase = mockk()
    }
}
