package com.proactivedevs.lessoner.config

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

/**
 * Boots the whole application against PostgreSQL (Testcontainers) with the production security configuration.
 *
 * Every integration test uses this same configuration, so Spring caches a single context and a single container
 * for the whole test run.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestContainersConfiguration::class)
annotation class IntegrationTest
