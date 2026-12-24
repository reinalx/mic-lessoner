package com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser

import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogCommand
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogUseCase
import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.user.PasswordHash
import com.proactivedevs.lessoner.domain.user.User
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ImportConfiguredUserHandler(
    private val userRepository: UserRepository,
    private val tagRepository: TagRepository,
    private val loginAttemptsRepository: LoginAttemptsRepository,
    private val seedInitialTagCatalogUseCase: SeedInitialTagCatalogUseCase,
) : ImportConfiguredUserUseCase {
    @Transactional
    override fun execute(command: ImportConfiguredUserCommand) {
        val isConfigured =
            listOf(command.username, command.passwordHash, command.ownerId).any { !it.isNullOrBlank() }
        when {
            !this.userRepository.isEmpty() ->
                if (isConfigured) log.warn("LESSONER_AUTH_* variables are no longer used: manage users with 'users'")

            isConfigured -> import(configuredUser(command))

            this.tagRepository.hasAnyInitialCatalog() -> throw ConfiguredUserImportException.OrphanedRecords()

            else -> log.warn("There are no users yet: create one with 'users add <username>'")
        }
    }

    private fun configuredUser(command: ImportConfiguredUserCommand): User {
        val username = command.username?.let(Username::ofOrNull)
        val passwordHash = command.passwordHash?.let(PasswordHash::ofOrNull)
        val ownerId = command.ownerId?.let(::ownerIdOrNull)
        if (username == null || passwordHash == null || ownerId == null) {
            throw ConfiguredUserImportException.InvalidConfiguration(
                listOfNotNull(
                    ConfiguredUserVariable.USERNAME.takeIf { username == null },
                    ConfiguredUserVariable.PASSWORD_HASH.takeIf { passwordHash == null },
                    ConfiguredUserVariable.OWNER_ID.takeIf { ownerId == null },
                ),
            )
        }
        return User(ownerId, username, passwordHash)
    }

    private fun ownerIdOrNull(raw: String): OwnerId? =
        try {
            OwnerId(UUID.fromString(raw.trim()))
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun import(user: User) {
        // The server and a users command may start at once: the second waits here and finds the user.
        this.loginAttemptsRepository.lockFor(user.username)
        if (!this.userRepository.isEmpty()) return

        this.userRepository.add(user)
        this.seedInitialTagCatalogUseCase.execute(SeedInitialTagCatalogCommand(user.ownerId.value))
        log.info("Configured user imported")
    }

    companion object {
        private val log = LoggerFactory.getLogger(ImportConfiguredUserHandler::class.java)
    }
}
