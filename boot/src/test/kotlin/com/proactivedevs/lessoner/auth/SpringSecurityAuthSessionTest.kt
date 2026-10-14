package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.domain.owner.OwnerId
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.core.context.SecurityContext
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.session.web.http.DefaultCookieSerializer
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import java.util.UUID

class SpringSecurityAuthSessionTest {
    private val csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse()
    private val authSession =
        SpringSecurityAuthSession(
            this.csrfTokenRepository,
            HttpSessionSecurityContextRepository(),
            DefaultCookieSerializer(),
        )
    private val request = MockHttpServletRequest()
    private val response = MockHttpServletResponse()
    private val ownerId = OwnerId(UUID.randomUUID())

    @BeforeEach
    fun bindRequest() = RequestContextHolder.setRequestAttributes(ServletRequestAttributes(this.request, this.response))

    @AfterEach
    fun clearRequest() {
        RequestContextHolder.resetRequestAttributes()
        SecurityContextHolder.clearContext()
    }

    @Test
    fun givenOwner_whenStart_thenStoresItsPrincipalInTheSession() {
        // When
        this.authSession.start(this.ownerId)

        // Then
        val context = this.request.getSession(false)?.getAttribute(SPRING_SECURITY_CONTEXT) as SecurityContext
        assertThat(context.authentication.isAuthenticated).isTrue()
        assertThat(context.authentication.principal).isEqualTo(OwnerPrincipal(this.ownerId.value))
        assertThat(context.authentication.name).isEqualTo(this.ownerId.value.toString())
    }

    @Test
    fun givenExistingSession_whenStart_thenChangesTheSessionId() {
        // Given
        val session = MockHttpSession()
        this.request.setSession(session)
        val previousId = session.id

        // When
        this.authSession.start(this.ownerId)

        // Then
        assertThat(this.request.getSession(false)?.id).isNotEqualTo(previousId)
    }

    @Test
    fun givenCsrfCookie_whenStart_thenRenewsIt() {
        // Given
        val csrfCookie = Cookie("XSRF-TOKEN", "previous")
        this.request.setCookies(csrfCookie)

        // When
        this.authSession.start(this.ownerId)

        // Then
        val cookies = this.response.cookies.filter { it.name == "XSRF-TOKEN" }
        assertThat(cookies.first().maxAge).isZero()
        assertThat(cookies.last().value).isNotEqualTo("previous")
        assertThat(cookies.last().maxAge).isNotZero()
    }

    @Test
    fun givenSession_whenEnd_thenInvalidatesItExpiresTheCookieAndRenewsTheCsrfCookie() {
        // Given
        val session = MockHttpSession()
        this.request.setSession(session)
        this.request.setCookies(Cookie("XSRF-TOKEN", "previous"))

        // When
        this.authSession.end()

        // Then
        assertThat(session.isInvalid).isTrue()
        assertThat(
            this.response.cookies
                .last { it.name == "SESSION" }
                .maxAge,
        ).isZero()
        val csrfCookie = this.response.cookies.last { it.name == "XSRF-TOKEN" }
        assertThat(csrfCookie.value).isNotEqualTo("previous")
    }

    @Test
    fun givenNoSession_whenEnd_thenStillExpiresTheCookie() {
        // When
        this.authSession.end()

        // Then
        assertThat(
            this.response.cookies
                .last { it.name == "SESSION" }
                .maxAge,
        ).isZero()
    }

    private companion object {
        const val SPRING_SECURITY_CONTEXT = "SPRING_SECURITY_CONTEXT"
    }
}
