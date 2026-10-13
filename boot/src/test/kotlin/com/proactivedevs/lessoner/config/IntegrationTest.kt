package com.proactivedevs.lessoner.config

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

// One configuration for every IT, so Spring reuses a single context and PostgreSQL container.
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestContainersConfiguration::class)
annotation class IntegrationTest
