package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.context.SecurityContextImpl
import java.util.UUID

class SecurityContextCurrentOwnerTest {
    private val currentOwner = SecurityContextCurrentOwner()

    @AfterEach
    fun clearContext() = SecurityContextHolder.clearContext()

    @Test
    fun givenAuthenticatedOwner_whenGet_thenReturnsItsOwnerId() {
        // Given
        val ownerId = UUID.randomUUID()
        val authentication =
            UsernamePasswordAuthenticationToken.authenticated(
                OwnerPrincipal(ownerId),
                null,
                emptyList<GrantedAuthority>(),
            )
        SecurityContextHolder.setContext(SecurityContextImpl(authentication))

        // When / Then
        assertThat(this.currentOwner.get()).isEqualTo(OwnerId(ownerId))
    }

    @Test
    fun givenNoAuthentication_whenGet_thenFailsWithUnauthenticated() {
        // When / Then
        assertThatThrownBy { this.currentOwner.get() }
            .isInstanceOfSatisfying(FunctionalException::class.java) {
                assertThat(it.code).isEqualTo(ErrorCode.UNAUTHENTICATED.code)
            }
    }

    @Test
    fun givenAnonymousAuthentication_whenGet_thenFailsWithUnauthenticated() {
        // Given
        val anonymous =
            AnonymousAuthenticationToken("key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"))
        SecurityContextHolder.setContext(SecurityContextImpl(anonymous))

        // When / Then
        assertThatThrownBy { this.currentOwner.get() }.isInstanceOf(FunctionalException::class.java)
    }
}
