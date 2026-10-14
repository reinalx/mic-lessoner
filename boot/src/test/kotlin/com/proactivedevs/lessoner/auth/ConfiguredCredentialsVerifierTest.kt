package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import java.util.UUID

class ConfiguredCredentialsVerifierTest {
    private val properties =
        AuthProperties(TestAuth.USERNAME, TestAuth.PASSWORD_HASH, UUID.fromString(TestAuth.OWNER_ID))
    private val verifier = ConfiguredCredentialsVerifier(this.properties, BCryptPasswordEncoder())

    @Test
    fun givenConfiguredCredentials_whenVerify_thenReturnsTheConfiguredOwner() {
        // When
        val ownerId = this.verifier.verify(Username.of(TestAuth.USERNAME), TestAuth.PASSWORD)

        // Then
        assertThat(ownerId).isEqualTo(OwnerId(UUID.fromString(TestAuth.OWNER_ID)))
    }

    @Test
    fun givenUsernameWithOtherCase_whenVerify_thenReturnsTheConfiguredOwner() {
        // When
        val ownerId = this.verifier.verify(Username.of(" LESSONER "), TestAuth.PASSWORD)

        // Then
        assertThat(ownerId).isNotNull()
    }

    @Test
    fun givenWrongPassword_whenVerify_thenReturnsNull() {
        // When / Then
        assertThat(this.verifier.verify(Username.of(TestAuth.USERNAME), "wrong")).isNull()
    }

    @Test
    fun givenAnotherUsername_whenVerify_thenReturnsNull() {
        // When / Then
        assertThat(this.verifier.verify(Username.of("someone-else"), TestAuth.PASSWORD)).isNull()
    }

    @Test
    fun givenPasswordLongerThan72Bytes_whenVerify_thenReturnsNull() {
        // When / Then
        assertThat(this.verifier.verify(Username.of(TestAuth.USERNAME), "ñ".repeat(40))).isNull()
    }

    @Test
    fun givenAnotherUsername_whenVerify_thenStillChecksThePasswordSoTimingDoesNotLeakIt() {
        // Given
        val encoder = mockk<PasswordEncoder>()
        every { encoder.matches(any(), any()) } returns true
        val verifier = ConfiguredCredentialsVerifier(this.properties, encoder)

        // When
        val ownerId = verifier.verify(Username.of("someone-else"), "any")

        // Then
        assertThat(ownerId).isNull()
        verify(exactly = 1) { encoder.matches("any", TestAuth.PASSWORD_HASH) }
    }
}
