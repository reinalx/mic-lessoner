package com.proactivedevs.lessoner.auth

import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.session.web.http.CookieSerializer
import org.springframework.session.web.http.SessionRepositoryFilter

@Configuration
class SessionConfig {
    @Bean
    fun sessionCookieRenewalFilter(
        cookieSerializer: CookieSerializer,
    ): FilterRegistrationBean<SessionCookieRenewalFilter> =
        FilterRegistrationBean(SessionCookieRenewalFilter(cookieSerializer)).apply {
            order = SessionRepositoryFilter.DEFAULT_ORDER + 1
        }
}
