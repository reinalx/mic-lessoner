package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.auth.AuthSession
import com.proactivedevs.lessoner.domain.owner.OwnerId
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy
import org.springframework.security.web.csrf.CsrfTokenRepository
import org.springframework.session.web.http.CookieSerializer
import org.springframework.stereotype.Component
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes

@Component
class SpringSecurityAuthSession(
    private val csrfTokenRepository: CsrfTokenRepository,
    private val securityContextRepository: SecurityContextRepository,
    private val cookieSerializer: CookieSerializer,
) : AuthSession {
    private val sessionStrategy =
        CompositeSessionAuthenticationStrategy(
            listOf(
                ChangeSessionIdAuthenticationStrategy(),
                CsrfAuthenticationStrategy(this.csrfTokenRepository).apply {
                    setRequestHandler(SpaCsrfTokenRequestHandler())
                },
            ),
        )

    override fun start(ownerId: OwnerId) {
        val (request, response) = currentExchange()
        val authentication =
            UsernamePasswordAuthenticationToken.authenticated(
                OwnerPrincipal(ownerId.value),
                null,
                emptyList<GrantedAuthority>(),
            )
        this.sessionStrategy.onAuthentication(authentication, request, response)
        val context = SecurityContextImpl(authentication)
        SecurityContextHolder.setContext(context)
        this.securityContextRepository.saveContext(context, request, response)
    }

    override fun end() {
        val (request, response) = currentExchange()
        SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().authentication)
        renewCsrfToken(request, response)
        expireSessionCookie(request, response)
    }

    private fun renewCsrfToken(
        request: HttpServletRequest,
        response: HttpServletResponse,
    ) {
        this.csrfTokenRepository.saveToken(null, request, response)
        this.csrfTokenRepository.saveToken(this.csrfTokenRepository.generateToken(request), request, response)
    }

    private fun expireSessionCookie(
        request: HttpServletRequest,
        response: HttpServletResponse,
    ) = this.cookieSerializer.writeCookieValue(CookieSerializer.CookieValue(request, response, ""))

    private fun currentExchange(): Pair<HttpServletRequest, HttpServletResponse> {
        val attributes = RequestContextHolder.currentRequestAttributes() as ServletRequestAttributes
        return attributes.request to checkNotNull(attributes.response)
    }
}
