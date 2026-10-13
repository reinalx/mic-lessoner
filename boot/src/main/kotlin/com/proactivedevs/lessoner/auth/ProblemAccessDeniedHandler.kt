package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.stereotype.Component

@Component
class ProblemAccessDeniedHandler(
    private val problemResponseWriter: ProblemResponseWriter,
) : AccessDeniedHandler {
    override fun handle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        accessDeniedException: AccessDeniedException,
    ) = this.problemResponseWriter.write(request, response, ErrorCode.ACCESS_DENIED)
}
