package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apirest.errors.GlobalExceptionHandler
import com.proactivedevs.lessoner.apirest.tags.TagRestMapperImpl
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.editentry.EditEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisteredEntry
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MockMvcResultMatchersDsl
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import java.time.Instant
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

    private val key = UUID.randomUUID()

    @BeforeEach
    fun resetMocks() {
        clearMocks(this.registerEntryUseCase, this.editEntryUseCase)
    }

    private val owner = OwnerId(UUID.randomUUID())
    private val now = Instant.parse("2026-10-14T10:15:30.123456Z")
    private val grammar = Tag.create(owner, TagName.of("Gramática"), TagColor.INDIGO, now)

    private fun entry(
        explanation: Explanation? = null,
        vararg tags: Tag,
    ) = TaggedEntry(
        Entry.register(
            owner,
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            explanation,
            tags.map { it.id }.toSet(),
            null,
            now,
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
            jsonPath("$.tags[0].color") { value("INDIGO") }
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

    @TestConfiguration
    class UseCases {
        @Bean
        fun registerEntryUseCase(): RegisterEntryUseCase = mockk()

        @Bean
        fun editEntryUseCase(): EditEntryUseCase = mockk()
    }
}
