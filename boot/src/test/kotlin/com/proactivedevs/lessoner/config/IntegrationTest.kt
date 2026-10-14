package com.proactivedevs.lessoner.config

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource

// One configuration for every IT, so Spring reuses a single context and PostgreSQL container.
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestContainersConfiguration::class)
@TestPropertySource(
    properties = [
        "lessoner.auth.username=${TestAuth.USERNAME}",
        "lessoner.auth.password-hash=${TestAuth.PASSWORD_HASH}",
        "lessoner.auth.owner-id=${TestAuth.OWNER_ID}",
    ],
)
annotation class IntegrationTest
