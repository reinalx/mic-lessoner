package com.proactivedevs.lessoner.apirest.entries

import com.proactivedevs.lessoner.apirest.errors.GlobalExceptionHandler
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryCommand
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisterEntryUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.registerentry.RegisteredEntry
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.owner.OwnerId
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
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.UUID

@WebMvcTest(controllers = [EntriesController::class])
@Import(EntryRestMapperImpl::class, EntriesControllerTest.UseCases::class)
class EntriesControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var registerEntryUseCase: RegisterEntryUseCase

    private val key = UUID.randomUUID()

    @BeforeEach
    fun resetMocks() {
        clearMocks(this.registerEntryUseCase)
    }

    private fun entry(explanation: Explanation? = null) =
        Entry.register(
            OwnerId(UUID.randomUUID()),
            EntryText.of("I have 30 years"),
            EntryText.of("I am 30 years old"),
            explanation,
            Instant.parse("2026-10-14T10:15:30.123456Z"),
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
            jsonPath("$.id") { value(entry.id.value.toString()) }
            jsonPath("$.originalText") { value("I have 30 years") }
            jsonPath("$.explanation") { value(null) }
            jsonPath("$.pending") { value(true) }
            jsonPath("$.occurredAt") { value("2026-10-14T10:15:30.123456Z") }
        }
        verify {
            registerEntryUseCase.execute(
                RegisterEntryCommand(IdempotencyKey(key), "I have 30 years", "I am 30 years old", null),
            )
        }
    }

    @Test
    fun registerEntry_withReplayedEntry_respondsOkWithExplanation() {
        // Given
        every { registerEntryUseCase.execute(any()) } returns
            RegisteredEntry(entry(Explanation.of("Age goes with to be")), replayed = true)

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

    @TestConfiguration
    class UseCases {
        @Bean
        fun registerEntryUseCase(): RegisterEntryUseCase = mockk()
    }
}
