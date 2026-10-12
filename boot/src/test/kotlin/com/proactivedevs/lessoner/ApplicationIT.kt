package com.proactivedevs.lessoner

import com.proactivedevs.lessoner.config.TestContainersConfiguration
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus

/**
 * Boots the whole application against PostgreSQL with the production security configuration.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestContainersConfiguration::class)
class ApplicationIT {
    @Autowired
    private lateinit var restTemplate: TestRestTemplate

    @Test
    fun health_isUpAndReachableWithoutAuthentication() {
        // When
        val response = this.restTemplate.getForEntity("/actuator/health", String::class.java)

        // Then
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body).contains("\"status\":\"UP\"")
    }

    @Test
    fun anyOtherEndpoint_isDeniedUntilUserAccessExists() {
        // When
        val response = this.restTemplate.getForEntity("/api/entries", String::class.java)

        // Then
        assertThat(response.statusCode).isEqualTo(HttpStatus.FORBIDDEN)
    }
}
