package com.proactivedevs.lessoner.auth

import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import java.net.URI

// These errors happen before the DispatcherServlet, so GlobalExceptionHandler never sees them.
@Component
class ProblemResponseWriter(
    private val objectMapper: ObjectMapper,
) {
    fun write(
        request: HttpServletRequest,
        response: HttpServletResponse,
        error: ErrorCode,
    ) {
        val problem =
            ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(error.status), error.message).apply {
                instance = URI.create(request.requestURI)
                setProperty("code", error.code)
            }
        response.status = error.status
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        this.objectMapper.writeValue(response.outputStream, problem)
    }
}
