package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.session.web.http.CookieSerializer
import org.springframework.stereotype.Component

@Component
class SessionAwareAuthenticationEntryPoint(
    private val problemResponseWriter: ProblemResponseWriter,
    private val cookieSerializer: CookieSerializer,
) : AuthenticationEntryPoint {
    override fun commence(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authException: AuthenticationException,
    ) {
        val sessionNoLongerValid = request.requestedSessionId != null && !request.isRequestedSessionIdValid
        if (sessionNoLongerValid) {
            this.cookieSerializer.writeCookieValue(CookieSerializer.CookieValue(request, response, ""))
        }
        val error = if (sessionNoLongerValid) ErrorCode.SESSION_EXPIRED else ErrorCode.UNAUTHENTICATED
        this.problemResponseWriter.write(request, response, error)
    }
}
