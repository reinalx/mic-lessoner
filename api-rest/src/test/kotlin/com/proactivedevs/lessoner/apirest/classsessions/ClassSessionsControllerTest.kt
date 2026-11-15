package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.apirest.entries.EntryRestMapperImpl
import com.proactivedevs.lessoner.apirest.tags.TagRestMapperImpl
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession.GetActiveClassSessionQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession.GetActiveClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries.ListClassSessionEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries.ListClassSessionEntriesUseCase
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.util.UUID

@WebMvcTest(controllers = [ClassSessionsController::class])
@Import(
    ClassSessionRestMapperImpl::class,
    ClassSessionValueMapper::class,
    ClassSessionEntriesRestMapperImpl::class,
    EntryRestMapperImpl::class,
    TagRestMapperImpl::class,
    ClassSessionsControllerTest.UseCases::class,
)
class ClassSessionsControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var startClassSessionUseCase: StartClassSessionUseCase

    @Autowired
    private lateinit var updateClassSessionUseCase: UpdateClassSessionUseCase

    @Autowired
    private lateinit var getActiveClassSessionUseCase: GetActiveClassSessionUseCase

    @Autowired
    private lateinit var listClassSessionEntriesUseCase: ListClassSessionEntriesUseCase

    private val id = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e")
    private val startedAt = Instant.parse("2026-10-13T10:00:00Z")
    private val session =
        ClassSession(
            id = ClassSessionId(this.id),
            ownerId = OwnerId(UUID.randomUUID()),
            title = ClassSessionTitle.of("Clase con Sarah"),
            note = ClassSessionNote.of("Passive voice"),
            startedAt = this.startedAt,
        )

    @BeforeEach
    fun resetMocks() {
        clearMocks(
            this.startClassSessionUseCase,
            this.updateClassSessionUseCase,
            this.getActiveClassSessionUseCase,
            this.listClassSessionEntriesUseCase,
        )
    }

    @Test
    fun start_withEmptyBody_respondsCreatedWithLocationAndDoesNotFinishActive() {
        // Given
        every { startClassSessionUseCase.execute(any()) } returns this.session.copy(title = null, note = null)

        // When / Then
        this.mockMvc
            .post("/api/class-sessions") {
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect {
                status { isCreated() }
                header { string("Location", "http://localhost/api/class-sessions/$id") }
                jsonPath("$.id") { value(id.toString()) }
                jsonPath("$.title") { value(null) }
                jsonPath("$.note") { value(null) }
                jsonPath("$.startedAt") { value("2026-10-13T10:00:00Z") }
                jsonPath("$.endedAt") { value(null) }
            }
        verify { startClassSessionUseCase.execute(StartClassSessionCommand(null, null, false)) }
    }

    @Test
    fun start_withTitleNoteAndFinishActive_passesThemToTheUseCase() {
        // Given
        every { startClassSessionUseCase.execute(any()) } returns this.session

        // When / Then
        this.mockMvc
            .post("/api/class-sessions") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"title": "Clase con Sarah", "note": "Passive voice", "finishActive": true}"""
            }.andExpect {
                status { isCreated() }
                jsonPath("$.title") { value("Clase con Sarah") }
            }
        verify { startClassSessionUseCase.execute(StartClassSessionCommand("Clase con Sarah", "Passive voice", true)) }
    }

    @Test
    fun start_withTooLongTitle_respondsBadRequestListingTheField() {
        // When / Then
        this.mockMvc
            .post("/api/class-sessions") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"title": "${"a".repeat(121)}"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
                jsonPath("$.errors[0].field") { value("title") }
            }
        verify(exactly = 0) { startClassSessionUseCase.execute(any()) }
    }

    @Test
    fun start_withTooLongNote_respondsBadRequestListingTheField() {
        // When / Then
        this.mockMvc
            .post("/api/class-sessions") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"note": "${"a".repeat(1001)}"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.errors[0].field") { value("note") }
            }
    }

    @Test
    fun start_whenThereIsAnActiveSession_respondsConflictWithIt() {
        // Given
        every { startClassSessionUseCase.execute(any()) } throws
            FunctionalException(
                ErrorCode.CLASS_SESSION_ALREADY_ACTIVE,
                mapOf("activeSession" to mapOf("id" to this.id, "startedAt" to this.startedAt, "endedAt" to null)),
            )

        // When / Then
        this.mockMvc
            .post("/api/class-sessions") {
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect {
                status { isConflict() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("CLASS_SESSION_ALREADY_ACTIVE") }
                jsonPath("$.details.activeSession.id") { value(id.toString()) }
                jsonPath("$.details.activeSession.startedAt") { value("2026-10-13T10:00:00Z") }
            }
    }

    @Test
    fun getActive_withActiveSession_respondsOkWithIt() {
        // Given
        every { getActiveClassSessionUseCase.execute(GetActiveClassSessionQuery) } returns this.session

        // When / Then
        this.mockMvc.get("/api/class-sessions/active").andExpect {
            status { isOk() }
            jsonPath("$.id") { value(id.toString()) }
            jsonPath("$.endedAt") { value(null) }
        }
    }

    @Test
    fun getActive_withoutActiveSession_respondsNoContent() {
        // Given
        every { getActiveClassSessionUseCase.execute(GetActiveClassSessionQuery) } returns null

        // When / Then
        this.mockMvc.get("/api/class-sessions/active").andExpect {
            status { isNoContent() }
            content { string("") }
        }
    }

    @Test
    fun update_respondsOkWithTheUpdatedSession() {
        // Given
        every { updateClassSessionUseCase.execute(any()) } returns this.session

        // When / Then
        this.mockMvc
            .patch("/api/class-sessions/$id") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"title": "Clase con Sarah", "note": null}"""
            }.andExpect {
                status { isOk() }
                jsonPath("$.title") { value("Clase con Sarah") }
            }
        verify { updateClassSessionUseCase.execute(UpdateClassSessionCommand(id, "Clase con Sarah", null)) }
    }

    @Test
    fun update_withTooLongTitle_respondsBadRequest() {
        // When / Then
        this.mockMvc
            .patch("/api/class-sessions/$id") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"title": "${"a".repeat(121)}"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
            }
    }

    @Test
    fun update_whenSessionNotFound_respondsNotFound() {
        // Given
        every { updateClassSessionUseCase.execute(any()) } throws FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)

        // When / Then
        this.mockMvc
            .patch("/api/class-sessions/$id") {
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect {
                status { isNotFound() }
                jsonPath("$.code") { value("RESOURCE_NOT_FOUND") }
            }
    }

    private fun entryOfSession(): TaggedEntry =
        TaggedEntry(
            Entry.register(
                session.ownerId,
                EntryText.of("I have 30 years"),
                EntryText.of("I am 30 years old"),
                null,
                emptySet(),
                session,
                startedAt.plusSeconds(60),
            ),
            emptyList(),
        )

    @Test
    fun listEntries_respondsWithEntriesAndCounters() {
        // Given
        val entries = listOf(entryOfSession(), entryOfSession())
        every { listClassSessionEntriesUseCase.execute(ListClassSessionEntriesQuery(id)) } returns
            ClassSessionEntries(entries, EntryCounts(errors = 2, improvements = 0))

        // When / Then
        this.mockMvc.get("/api/class-sessions/$id/entries").andExpect {
            status { isOk() }
            jsonPath("$.errorCount") { value(2) }
            jsonPath("$.improvementCount") { value(0) }
            jsonPath("$.entries.length()") { value(2) }
            jsonPath("$.entries[0].classSessionId") { value(id.toString()) }
            jsonPath("$.entries[0].originalText") { value("I have 30 years") }
            jsonPath("$.entries[0].tags") { isEmpty() }
        }
    }

    @Test
    fun listEntries_withoutEntries_respondsWithEmptyListAndZeroCounters() {
        // Given
        every { listClassSessionEntriesUseCase.execute(any()) } returns
            ClassSessionEntries(emptyList(), EntryCounts(0, 0))

        // When / Then
        this.mockMvc.get("/api/class-sessions/$id/entries").andExpect {
            status { isOk() }
            jsonPath("$.entries") { isEmpty() }
            jsonPath("$.errorCount") { value(0) }
            jsonPath("$.improvementCount") { value(0) }
        }
    }

    @Test
    fun listEntries_whenTheSessionIsNotFound_respondsNotFound() {
        // Given
        every { listClassSessionEntriesUseCase.execute(any()) } throws FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)

        // When / Then
        this.mockMvc.get("/api/class-sessions/$id/entries").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("RESOURCE_NOT_FOUND") }
        }
    }

    @Test
    fun listEntries_withIdThatIsNotAUuid_respondsBadRequest() {
        // When / Then
        this.mockMvc.get("/api/class-sessions/abc/entries").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value("id") }
        }
        verify(exactly = 0) { listClassSessionEntriesUseCase.execute(any()) }
    }

    @TestConfiguration(proxyBeanMethods = false)
    class UseCases {
        @Bean
        fun startClassSessionUseCase(): StartClassSessionUseCase = mockk()

        @Bean
        fun updateClassSessionUseCase(): UpdateClassSessionUseCase = mockk()

        @Bean
        fun getActiveClassSessionUseCase(): GetActiveClassSessionUseCase = mockk()

        @Bean
        fun listClassSessionEntriesUseCase(): ListClassSessionEntriesUseCase = mockk()
    }
}
