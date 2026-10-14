package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.apirest.entries.EntryRestMapperImpl
import com.proactivedevs.lessoner.apirest.tags.TagRestMapperImpl
import com.proactivedevs.lessoner.application.ports.input.commands.finishclasssession.FinishClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.finishclasssession.FinishClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.startclasssession.StartClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionCommand
import com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession.UpdateClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession.GetActiveClassSessionQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getactiveclasssession.GetActiveClassSessionUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getclasssessionsummary.GetClassSessionSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getclasssessionsummary.GetClassSessionSummaryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries.ListClassSessionEntriesQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries.ListClassSessionEntriesUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessions.ListClassSessionsQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listclasssessions.ListClassSessionsUseCase
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionEntries
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionList
import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionMonthCount
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassEntryStats
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionOverview
import com.proactivedevs.lessoner.domain.classsession.ClassSessionSummary
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryCounts
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagColor
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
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

    @Autowired
    private lateinit var finishClassSessionUseCase: FinishClassSessionUseCase

    @Autowired
    private lateinit var getClassSessionSummaryUseCase: GetClassSessionSummaryUseCase

    @Autowired
    private lateinit var listClassSessionsUseCase: ListClassSessionsUseCase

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
            this.finishClassSessionUseCase,
            this.getClassSessionSummaryUseCase,
            this.listClassSessionsUseCase,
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

    private val endedAt = Instant.parse("2026-10-13T11:05:00Z")

    @Test
    fun finish_respondsOkWithTheFinishedSession() {
        // Given
        every { finishClassSessionUseCase.execute(any()) } returns this.session.copy(endedAt = this.endedAt)

        // When / Then
        this.mockMvc.post("/api/class-sessions/$id/finish").andExpect {
            status { isOk() }
            jsonPath("$.id") { value(id.toString()) }
            jsonPath("$.startedAt") { value("2026-10-13T10:00:00Z") }
            jsonPath("$.endedAt") { value("2026-10-13T11:05:00Z") }
        }
        verify { finishClassSessionUseCase.execute(FinishClassSessionCommand(id)) }
    }

    @Test
    fun finish_whenAlreadyFinished_respondsConflict() {
        // Given
        every { finishClassSessionUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.CLASS_SESSION_ALREADY_FINISHED)

        // When / Then
        this.mockMvc.post("/api/class-sessions/$id/finish").andExpect {
            status { isConflict() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("CLASS_SESSION_ALREADY_FINISHED") }
        }
    }

    @Test
    fun finish_whenTheSessionIsNotFound_respondsNotFound() {
        // Given
        every { finishClassSessionUseCase.execute(any()) } throws FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)

        // When / Then
        this.mockMvc.post("/api/class-sessions/$id/finish").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("RESOURCE_NOT_FOUND") }
        }
    }

    @Test
    fun finish_withIdThatIsNotAUuid_respondsBadRequest() {
        // When / Then
        this.mockMvc.post("/api/class-sessions/abc/finish").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
        }
        verify(exactly = 0) { finishClassSessionUseCase.execute(any()) }
    }

    private fun summary(session: ClassSession): ClassSessionSummary {
        val grammar = Tag.create(session.ownerId, TagName.of("Gramática"), TagColor.INDIGO, startedAt)
        return ClassSessionSummary(
            session = session,
            durationMinutes = session.durationMinutes(),
            counts = EntryCounts(errors = 6, improvements = 0),
            entryCount = 6,
            pendingCount = 2,
            topTags = listOf(TagUsage(grammar, 4)),
        )
    }

    @Test
    fun summary_respondsWithEveryField() {
        // Given
        every { getClassSessionSummaryUseCase.execute(GetClassSessionSummaryQuery(id)) } returns
            summary(this.session.copy(endedAt = this.endedAt))

        // When / Then
        this.mockMvc.get("/api/class-sessions/$id/summary").andExpect {
            status { isOk() }
            jsonPath("$.session.id") { value(id.toString()) }
            jsonPath("$.session.endedAt") { value("2026-10-13T11:05:00Z") }
            jsonPath("$.durationMinutes") { value(65) }
            jsonPath("$.entryCount") { value(6) }
            jsonPath("$.errorCount") { value(6) }
            jsonPath("$.improvementCount") { value(0) }
            jsonPath("$.pendingCount") { value(2) }
            jsonPath("$.topTags.length()") { value(1) }
            jsonPath("$.topTags[0].tag.name") { value("Gramática") }
            jsonPath("$.topTags[0].tag.color") { value("INDIGO") }
            jsonPath("$.topTags[0].count") { value(4) }
        }
    }

    @Test
    fun summary_ofAnActiveSession_hasNoDuration() {
        // Given
        every { getClassSessionSummaryUseCase.execute(any()) } returns summary(this.session)

        // When / Then
        this.mockMvc.get("/api/class-sessions/$id/summary").andExpect {
            status { isOk() }
            jsonPath("$.session.endedAt") { value(null) }
            jsonPath("$.durationMinutes") { value(null) }
        }
    }

    @Test
    fun summary_whenTheSessionIsNotFound_respondsNotFound() {
        // Given
        every { getClassSessionSummaryUseCase.execute(any()) } throws FunctionalException(ErrorCode.RESOURCE_NOT_FOUND)

        // When / Then
        this.mockMvc.get("/api/class-sessions/$id/summary").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("RESOURCE_NOT_FOUND") }
        }
    }

    @Test
    fun summary_withIdThatIsNotAUuid_respondsBadRequest() {
        // When / Then
        this.mockMvc.get("/api/class-sessions/abc/summary").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
        }
        verify(exactly = 0) { getClassSessionSummaryUseCase.execute(any()) }
    }

    private fun classList(): ClassSessionList {
        val finished = this.session.copy(endedAt = this.endedAt)
        val overview =
            ClassSessionOverview(finished, 65, ClassEntryStats(EntryCounts(errors = 6, improvements = 0), 6, 2))
        return ClassSessionList(
            SearchResult(listOf(overview), totalElements = 45, totalPages = 3, page = 1, size = 20),
            listOf(ClassSessionMonthCount(YearMonth.of(2026, 10), 4)),
        )
    }

    @Test
    fun list_respondsWithEveryField() {
        // Given
        every { listClassSessionsUseCase.execute(ListClassSessionsQuery(1, 20, ZoneId.of("Europe/Madrid"))) } returns
            classList()

        // When / Then
        this.mockMvc.get("/api/class-sessions?timeZone=Europe/Madrid&page=1").andExpect {
            status { isOk() }
            jsonPath("$.items.length()") { value(1) }
            jsonPath("$.items[0].session.id") { value(id.toString()) }
            jsonPath("$.items[0].session.endedAt") { value("2026-10-13T11:05:00Z") }
            jsonPath("$.items[0].durationMinutes") { value(65) }
            jsonPath("$.items[0].entryCount") { value(6) }
            jsonPath("$.items[0].errorCount") { value(6) }
            jsonPath("$.items[0].improvementCount") { value(0) }
            jsonPath("$.items[0].pendingCount") { value(2) }
            jsonPath("$.items[0].topTags") { doesNotExist() }
            jsonPath("$.months[0].month") { value("2026-10") }
            jsonPath("$.months[0].classCount") { value(4) }
            jsonPath("$.page") { value(1) }
            jsonPath("$.size") { value(20) }
            jsonPath("$.totalElements") { value(45) }
            jsonPath("$.totalPages") { value(3) }
        }
    }

    @Test
    fun list_withoutPageNorSize_asksForTheFirstPageOfTwenty() {
        // Given
        every { listClassSessionsUseCase.execute(any()) } returns classList()

        // When
        this.mockMvc.get("/api/class-sessions?timeZone=UTC").andExpect { status { isOk() } }

        // Then
        verify { listClassSessionsUseCase.execute(ListClassSessionsQuery(0, 20, ZoneId.of("UTC"))) }
    }

    @ParameterizedTest
    @ValueSource(strings = ["Europe/Atlantis", "+02:00", "Z", "", "not a zone"])
    fun list_withATimeZoneThatIsNotARegion_respondsBadRequestOnTimeZone(timeZone: String) {
        // When / Then
        this.mockMvc.get("/api/class-sessions") { param("timeZone", timeZone) }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value("timeZone") }
        }
        verify(exactly = 0) { listClassSessionsUseCase.execute(any()) }
    }

    @Test
    fun list_withoutTimeZone_respondsBadRequestOnTimeZone() {
        // When / Then
        this.mockMvc.get("/api/class-sessions").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value("timeZone") }
        }
    }

    @ParameterizedTest
    @CsvSource("size,0", "size,51", "size,abc", "page,-1", "page,abc")
    fun list_withAPageOrSizeOutOfRange_respondsBadRequestOnThatParameter(
        parameter: String,
        value: String,
    ) {
        // When / Then
        this.mockMvc.get("/api/class-sessions?timeZone=UTC&$parameter=$value").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.errors[0].field") { value(parameter) }
        }
        verify(exactly = 0) { listClassSessionsUseCase.execute(any()) }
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

        @Bean
        fun finishClassSessionUseCase(): FinishClassSessionUseCase = mockk()

        @Bean
        fun getClassSessionSummaryUseCase(): GetClassSessionSummaryUseCase = mockk()

        @Bean
        fun listClassSessionsUseCase(): ListClassSessionsUseCase = mockk()
    }
}
