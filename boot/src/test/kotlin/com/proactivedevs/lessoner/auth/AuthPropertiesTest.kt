package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.config.TestAuth
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Configuration

class AuthPropertiesTest {
    private val runner =
        ApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration::class.java,
                ),
            ).withUserConfiguration(PropertiesConfiguration::class.java)

    @Test
    fun givenAllProperties_whenStart_thenBindsThem() {
        // When / Then
        this.runner.withPropertyValues(*validProperties()).run { context ->
            assertThat(context).hasNotFailed()
            val properties = context.getBean(AuthProperties::class.java)
            assertThat(properties.username).isEqualTo(TestAuth.USERNAME)
            assertThat(properties.passwordHash).isEqualTo(TestAuth.PASSWORD_HASH)
            assertThat(properties.ownerId).isEqualTo(TestAuth.OWNER_ID)
        }
    }

    @Test
    fun givenNoProperties_whenStart_thenStartsWithoutThem() {
        // When / Then
        this.runner.run { context ->
            assertThat(context).hasNotFailed()
            assertThat(context.getBean(AuthProperties::class.java)).isEqualTo(AuthProperties(null, null, null))
        }
    }

    @Test
    fun givenProperties_whenToString_thenDoesNotExposeThePasswordHash() {
        // Given
        val properties = AuthProperties(TestAuth.USERNAME, TestAuth.PASSWORD_HASH, TestAuth.OWNER_ID)

        // When / Then
        assertThat(properties.toString()).doesNotContain(TestAuth.PASSWORD_HASH)
    }

    private fun validProperties() =
        arrayOf(
            "lessoner.auth.username=${TestAuth.USERNAME}",
            "lessoner.auth.password-hash=${TestAuth.PASSWORD_HASH}",
            "lessoner.auth.owner-id=${TestAuth.OWNER_ID}",
        )

    @Configuration
    @EnableConfigurationProperties(AuthProperties::class)
    class PropertiesConfiguration
}
