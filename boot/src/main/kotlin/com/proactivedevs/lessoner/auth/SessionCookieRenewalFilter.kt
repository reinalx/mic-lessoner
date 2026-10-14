package com.proactivedevs.lessoner.auth

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.web.util.OnCommittedResponseWrapper
import org.springframework.session.web.http.CookieSerializer
import org.springframework.web.filter.OncePerRequestFilter

// Spring Session only writes the cookie when the session id changes; this one slides the cookie expiry too.
class SessionCookieRenewalFilter(
    private val cookieSerializer: CookieSerializer,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val renewing = RenewingResponse(request, response)
        try {
            filterChain.doFilter(request, renewing)
        } finally {
            renewing.renewCookie()
        }
    }

    private inner class RenewingResponse(
        private val request: HttpServletRequest,
        val original: HttpServletResponse,
    ) : OnCommittedResponseWrapper(original) {
        private var renewed = false

        override fun onResponseCommitted() {
            renewCookie()
            disableOnResponseCommitted()
        }

        fun renewCookie() {
            if (this.renewed || this.original.isCommitted) return
            this.renewed = true
            val session = this.request.getSession(false) ?: return
            if (session.id == this.request.requestedSessionId) {
                this@SessionCookieRenewalFilter.cookieSerializer.writeCookieValue(
                    CookieSerializer.CookieValue(this.request, this.original, session.id),
                )
            }
        }
    }
}
