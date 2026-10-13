package com.proactivedevs.lessoner.auth

import com.fasterxml.jackson.databind.ObjectMapper
import com.proactivedevs.lessoner.application.ports.output.auth.PasswordFingerprintRepository
import com.proactivedevs.lessoner.config.AuthClient
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.config.TestAuth
import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import java.util.UUID

@IntegrationTest
class PasswordRotationIT {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var passwordRotationCheck: PasswordRotationCheck

    @Autowired
    private lateinit var passwordFingerprintRepository: PasswordFingerprintRepository

    private lateinit var client: AuthClient

    private val ownerId = OwnerId(UUID.fromString(TestAuth.OWNER_ID))

    @BeforeEach
    fun cleanState() {
        this.jdbcTemplate.update("delete from lessoner.login_attempt")
        this.jdbcTemplate.update("delete from lessoner.spring_session")
        this.client = AuthClient(this.mockMvc)
        this.passwordRotationCheck.run()
    }

    @Test
    fun startup_withAnotherPasswordHash_closesAllSessionsAndStoresTheNewFingerprint() {
        // Given
        val phone = this.client.newSession()
        val laptop = this.client.newSession()
        this.passwordFingerprintRepository.save(this.ownerId, PasswordFingerprint.of("previous hash"))

        // When
        this.passwordRotationCheck.run()

        // Then
        listOf(phone, laptop).forEach {
            val result = this.client.me(it)
            assertThat(result.response.status).isEqualTo(401)
            assertThat(this.objectMapper.readTree(result.response.contentAsString)["code"].asText())
                .isEqualTo("SESSION_EXPIRED")
        }
        assertThat(this.passwordFingerprintRepository.find(this.ownerId))
            .isEqualTo(PasswordFingerprint.of(TestAuth.PASSWORD_HASH))
        assertThat(
            this.client
                .logIn()
                .response.status,
        ).isEqualTo(204)
    }

    @Test
    fun startup_withTheSamePasswordHash_keepsTheSessions() {
        // Given
        val session = this.client.newSession()

        // When
        this.passwordRotationCheck.run()

        // Then
        assertThat(
            this.client
                .me(session)
                .response.status,
        ).isEqualTo(204)
    }
}
