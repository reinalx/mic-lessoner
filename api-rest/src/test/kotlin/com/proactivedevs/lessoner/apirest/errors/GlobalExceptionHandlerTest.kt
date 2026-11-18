package com.proactivedevs.lessoner.apirest.errors

import com.fasterxml.jackson.annotation.JsonProperty
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@WebMvcTest(controllers = [ErrorsTestController::class, NotValidatedTestController::class])
class GlobalExceptionHandlerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun functionalException_returnsProblemWithItsErrorCodeStatusAndDetails() {
        this.mockMvc.get("/test/functional").andExpect {
            status { isNotFound() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.status") { value(404) }
            jsonPath("$.title") { value("Not Found") }
            jsonPath("$.detail") { value(ErrorCode.RESOURCE_NOT_FOUND.message) }
            jsonPath("$.code") { value(ErrorCode.RESOURCE_NOT_FOUND.code) }
            jsonPath("$.details.resourceId") { value(42) }
        }
    }

    @Test
    fun invalidBody_returnsBadRequestListingTheInvalidFields() {
        this.mockMvc
            .post("/test/body") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"name": " "}"""
            }.andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
                jsonPath("$.errors[0].field") { value("name") }
                jsonPath("$.errors[0].message") { isNotEmpty() }
            }
    }

    @Test
    fun missingRequiredField_returnsBadRequestListingTheMissingField() {
        this.mockMvc
            .post("/test/body") {
                contentType = MediaType.APPLICATION_JSON
                content = "{}"
            }.andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
                jsonPath("$.errors[0].field") { value("name") }
            }
    }

    @Test
    fun missingRequiredNestedField_returnsBadRequestListingItsPath() {
        this.mockMvc
            .post("/test/body") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"name": "x", "owner": {}}"""
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
                jsonPath("$.errors[0].field") { value("owner.id") }
            }
    }

    @Test
    fun malformedNestedValue_returnsBadRequestListingItsPath() {
        this.mockMvc
            .post("/test/body") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"name": "x", "owner": {"id": "abc"}}"""
            }.andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
                jsonPath("$.errors[0].field") { value("owner.id") }
            }
    }

    @Test
    fun invalidParameter_returnsBadRequestListingTheInvalidParameter() {
        this.mockMvc.get("/test/params?size=0").andExpect {
            status { isBadRequest() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value("size") }
        }
    }

    @Test
    fun invalidParameterWithoutValidatedController_returnsTheSameValidationProblem() {
        this.mockMvc.get("/test/method-validation?size=0").andExpect {
            status { isBadRequest() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value("size") }
        }
    }

    @Test
    fun missingRequiredParameter_returnsBadRequestListingIt() {
        this.mockMvc.get("/test/params").andExpect {
            status { isBadRequest() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value("size") }
            jsonPath("$.errors[0].message") { value("is required") }
        }
    }

    @Test
    fun parameterThatIsNotANumber_returnsBadRequestListingIt() {
        this.mockMvc.get("/test/params?size=abc").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value("size") }
        }
    }

    @Test
    fun invalidRequestParameterException_returnsBadRequestListingItsField() {
        this.mockMvc.get("/test/invalid-parameter").andExpect {
            status { isBadRequest() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value(GlobalExceptionHandler.VALIDATION_ERROR) }
            jsonPath("$.errors[0].field") { value("timeZone") }
        }
    }

    @Test
    fun unreadableBody_returnsBadRequestFromSpringMvcHandling() {
        this.mockMvc
            .post("/test/body") {
                contentType = MediaType.APPLICATION_JSON
                content = "{not json"
            }.andExpect {
                status { isBadRequest() }
                content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            }
    }

    @Test
    fun unexpectedException_returnsInternalServerErrorWithoutInternalDetails() {
        this.mockMvc.get("/test/unexpected").andExpect {
            status { isInternalServerError() }
            content { contentType(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value(GlobalExceptionHandler.INTERNAL_SERVER_ERROR) }
            jsonPath("$.detail") { value("An unexpected error occurred") }
        }
    }
}

@RestController
@Validated
class ErrorsTestController {
    @GetMapping("/test/functional")
    fun functional(): Unit = throw FunctionalException(ErrorCode.RESOURCE_NOT_FOUND, mapOf("resourceId" to 42))

    @PostMapping("/test/body")
    fun body(
        @Valid @RequestBody body: TestBody,
    ): TestBody = body

    @GetMapping("/test/params")
    fun params(
        @RequestParam @Min(1) size: Int,
    ): Int = size

    @GetMapping("/test/invalid-parameter")
    fun invalidParameter(): Unit = throw InvalidRequestParameterException("timeZone")

    @GetMapping("/test/unexpected")
    fun unexpected(): Unit = throw IllegalStateException("database password leaked in a message")

    data class TestBody(
        @field:NotBlank val name: String,
        val owner: TestOwner? = null,
    )

    data class TestOwner(
        @get:JsonProperty("id", required = true) val id: UUID?,
    )
}

@RestController
class NotValidatedTestController {
    @GetMapping("/test/method-validation")
    fun params(
        @RequestParam @Min(1) size: Int,
    ): Int = size
}
