package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.auth.PasswordFingerprintRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

@IntegrationTest
class PasswordFingerprintRepositoryIT {
    @Autowired
    private lateinit var repository: PasswordFingerprintRepository

    private val ownerId = OwnerId(UUID.randomUUID())

    @Test
    fun givenNoFingerprint_whenFind_thenReturnsNull() {
        // When / Then
        assertThat(this.repository.find(this.ownerId)).isNull()
    }

    @Test
    fun givenSavedFingerprint_whenFind_thenReturnsIt() {
        // Given
        val fingerprint = PasswordFingerprint.of("first hash")
        this.repository.save(this.ownerId, fingerprint)

        // When / Then
        assertThat(this.repository.find(this.ownerId)).isEqualTo(fingerprint)
    }

    @Test
    fun givenSavedFingerprint_whenSaveAnother_thenReplacesIt() {
        // Given
        this.repository.save(this.ownerId, PasswordFingerprint.of("first hash"))
        val replacement = PasswordFingerprint.of("second hash")

        // When
        this.repository.save(this.ownerId, replacement)

        // Then
        assertThat(this.repository.find(this.ownerId)).isEqualTo(replacement)
    }
}
