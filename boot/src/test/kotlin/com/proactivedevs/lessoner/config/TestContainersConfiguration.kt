package com.proactivedevs.lessoner.config

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.PostgreSQLContainer

@TestConfiguration(proxyBeanMethods = false)
class TestContainersConfiguration {
    @Bean
    @ServiceConnection
    fun postgresContainer(): PostgreSQLContainer<*> =
        PostgreSQLContainer("postgres:16")
            .withDatabaseName("lessoner")
            .withUsername("lessoner")
            .withPassword("lessoner")
            .withInitScript("compose/postgres/init/initdb.sql")
}
