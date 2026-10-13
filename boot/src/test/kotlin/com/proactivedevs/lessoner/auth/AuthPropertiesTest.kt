package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.config.TestAuth
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.context.properties.bind.validation.BindValidationException
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Configuration
import org.springframework.validation.FieldError
import java.util.UUID

class AuthPropertiesTest {
    private val runner =
        ApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration::class.java,
                    ValidationAutoConfiguration::class.java,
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
            assertThat(properties.ownerId).isEqualTo(UUID.fromString(TestAuth.OWNER_ID))
        }
    }

    @Test
    fun givenNoProperties_whenStart_thenFailsNamingEveryMissingProperty() {
        // When / Then
        this.runner.run { context ->
            assertThat(context).hasFailed()
            assertThat(
                invalidFields(context.startupFailure),
            ).containsExactlyInAnyOrder("username", "passwordHash", "ownerId")
        }
    }

    @Test
    fun givenPasswordThatIsNotABcryptHash_whenStart_thenFailsNamingTheProperty() {
        // When / Then
        this.runner.withPropertyValues(*validProperties(passwordHash = "plain-text-password")).run { context ->
            assertThat(context).hasFailed()
            assertThat(context.startupFailure).hasStackTraceContaining("lessoner.auth.password-hash")
        }
    }

    @Test
    fun givenOwnerIdThatIsNotAUuid_whenStart_thenFails() {
        // When / Then
        this.runner.withPropertyValues(*validProperties(ownerId = "not-a-uuid")).run { context ->
            assertThat(context).hasFailed()
            assertThat(context.startupFailure).hasStackTraceContaining("lessoner.auth.owner-id")
        }
    }

    @Test
    fun givenProperties_whenToString_thenDoesNotExposeThePasswordHash() {
        // Given
        val properties = AuthProperties(TestAuth.USERNAME, TestAuth.PASSWORD_HASH, UUID.fromString(TestAuth.OWNER_ID))

        // When / Then
        assertThat(properties.toString()).doesNotContain(TestAuth.PASSWORD_HASH)
    }

    private fun invalidFields(failure: Throwable?): List<String> {
        val cause = generateSequence(failure) { it.cause }.filterIsInstance<BindValidationException>().first()
        return cause.validationErrors.allErrors
            .filterIsInstance<FieldError>()
            .map { it.field }
            .distinct()
    }

    private fun validProperties(
        passwordHash: String = TestAuth.PASSWORD_HASH,
        ownerId: String = TestAuth.OWNER_ID,
    ) = arrayOf(
        "lessoner.auth.username=${TestAuth.USERNAME}",
        "lessoner.auth.password-hash=$passwordHash",
        "lessoner.auth.owner-id=$ownerId",
    )

    @Configuration
    @EnableConfigurationProperties(AuthProperties::class)
    class PropertiesConfiguration
}
