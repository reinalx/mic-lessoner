package com.proactivedevs.lessoner.apirest.auth

import com.proactivedevs.lessoner.apirest.errors.GlobalExceptionHandler
import com.proactivedevs.lessoner.application.ports.input.commands.login.LogInCommand
import com.proactivedevs.lessoner.application.ports.input.commands.login.LogInUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.logout.LogOutCommand
import com.proactivedevs.lessoner.application.ports.input.commands.logout.LogOutUseCase
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.justRun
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
import org.springframework.test.web.servlet.post

@WebMvcTest(controllers = [AuthController::class])
@Import(AuthRestMapperImpl::class, AuthControllerTest.UseCases::class)
class AuthControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var logInUseCase: LogInUseCase

    @Autowired
    private lateinit var logOutUseCase: LogOutUseCase

    @BeforeEach
    fun resetMocks() {
        clearMocks(this.logInUseCase, this.logOutUseCase)
    }

    @Test
    fun logIn_withCredentials_respondsNoContentAndLogsInWithThem() {
        // Given
        justRun { this@AuthControllerTest.logInUseCase.execute(any()) }

        // When / Then
        this.mockMvc
            .post("/api/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"username": "lessoner", "password": "secret"}"""
            }.andExpect {
                status { isNoContent() }
                content { string("") }
            }
        verify { logInUseCase.execute(LogInCommand("lessoner", "secret")) }
    }

    @Test
    fun logIn_withoutUsername_respondsBadRequestListingTheField() {
        // When / Then
        this.mockMvc
            .post("/api/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"password": "secret"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
                jsonPath("$.errors[0].field") { value("username") }
            }
        verify(exactly = 0) { logInUseCase.execute(any()) }
    }

    @Test
    fun logIn_withPasswordLongerThanBcryptLimit_respondsBadRequest() {
        // When / Then
        this.mockMvc
            .post("/api/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"username": "lessoner", "password": "${"a".repeat(73)}"}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.errors[0].field") { value("password") }
            }
    }

    @Test
    fun logIn_whenWrongCredentials_respondsUnauthorizedWithInvalidCredentials() {
        // Given
        every { this@AuthControllerTest.logInUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.INVALID_CREDENTIALS)

        // When / Then
        this.mockMvc
            .post("/api/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"username": "lessoner", "password": "wrong"}"""
            }.andExpect {
                status { isUnauthorized() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("INVALID_CREDENTIALS") }
            }
    }

    @Test
    fun logIn_whenLocked_respondsTooManyRequestsWithRetryAfterSeconds() {
        // Given
        every { this@AuthControllerTest.logInUseCase.execute(any()) } throws
            FunctionalException(ErrorCode.LOGIN_LOCKED, mapOf("retryAfterSeconds" to 900L))

        // When / Then
        this.mockMvc
            .post("/api/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"username": "lessoner", "password": "secret"}"""
            }.andExpect {
                status { isTooManyRequests() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("LOGIN_LOCKED") }
                jsonPath("$.details.retryAfterSeconds") { value(900) }
            }
    }

    @Test
    fun logOut_respondsNoContentAndLogsOut() {
        // Given
        justRun { this@AuthControllerTest.logOutUseCase.execute(any()) }

        // When / Then
        this.mockMvc.post("/api/auth/logout").andExpect { status { isNoContent() } }
        verify { logOutUseCase.execute(LogOutCommand) }
    }

    @Test
    fun checkSession_respondsNoContentWithoutBody() {
        // When / Then
        this.mockMvc.get("/api/auth/me").andExpect {
            status { isNoContent() }
            content { string("") }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    class UseCases {
        @Bean
        fun logInUseCase(): LogInUseCase = mockk()

        @Bean
        fun logOutUseCase(): LogOutUseCase = mockk()
    }
}
