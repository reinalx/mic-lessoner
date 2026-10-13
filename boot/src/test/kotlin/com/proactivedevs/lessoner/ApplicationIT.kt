package com.proactivedevs.lessoner

import com.proactivedevs.lessoner.config.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType

@IntegrationTest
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
    fun api_withoutSession_respondsUnauthenticatedProblem() {
        // When
        val response = this.restTemplate.getForEntity("/api/entries", String::class.java)

        // Then
        assertThat(response.statusCode).isEqualTo(HttpStatus.UNAUTHORIZED)
        assertThat(response.headers.contentType).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON)
        assertThat(response.body).contains("\"code\":\"UNAUTHENTICATED\"")
    }
}
