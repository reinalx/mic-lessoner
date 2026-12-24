package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.user.PasswordHash
import com.proactivedevs.lessoner.domain.user.User
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.util.UUID

class StoredCredentialsVerifierTest {
    private val encoder = spyk(BCryptPasswordEncoder(4))
    private val userRepository = mockk<UserRepository>()
    private val verifier = StoredCredentialsVerifier(this.userRepository, this.encoder)

    private val username = Username.of("ana")
    private val user =
        User(OwnerId(UUID.randomUUID()), this.username, PasswordHash.of(this.encoder.encode(PASSWORD)))

    @Test
    fun givenActiveUserAndItsPassword_whenVerify_thenReturnsItsOwner() {
        assertThat(verifyWith(this.user, PASSWORD)).isEqualTo(this.user.ownerId)
    }

    @Test
    fun givenWrongPassword_whenVerify_thenReturnsNull() {
        assertThat(verifyWith(this.user, "another-password")).isNull()
    }

    @Test
    fun givenUnknownUser_whenVerify_thenStillChecksAHashAndReturnsNull() {
        assertThat(verifyWith(null, PASSWORD)).isNull()
    }

    @Test
    fun givenInactiveUser_whenVerify_thenStillChecksAHashAndReturnsNull() {
        assertThat(verifyWith(this.user.deactivate(), PASSWORD)).isNull()
    }

    private fun verifyWith(
        stored: User?,
        password: String,
    ): OwnerId? {
        every { userRepository.find(username) } returns stored
        val ownerId = this.verifier.verify(this.username, password)
        verify(exactly = 1) { encoder.matches(password, any()) }
        return ownerId
    }

    private companion object {
        const val PASSWORD = "secret-password"
    }
}
