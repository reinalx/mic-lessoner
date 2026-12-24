package com.proactivedevs.lessoner.application.ports.input.commands.createuser

import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogCommand
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogUseCase
import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.user.PasswordHasher
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.user.NewPassword
import com.proactivedevs.lessoner.domain.user.User
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class CreateUserHandler(
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val loginAttemptsRepository: LoginAttemptsRepository,
    private val seedInitialTagCatalogUseCase: SeedInitialTagCatalogUseCase,
) : CreateUserUseCase {
    @Transactional
    override fun execute(command: CreateUserCommand) {
        val username = Username.of(command.username)
        val passwordHash = this.passwordHasher.hash(NewPassword.of(command.password))
        val attempts = this.loginAttemptsRepository.lockFor(username)
        val user = User(OwnerId(UUID.randomUUID()), username, passwordHash)

        this.userRepository.add(user)
        this.loginAttemptsRepository.save(attempts.registerSuccess())
        this.seedInitialTagCatalogUseCase.execute(SeedInitialTagCatalogCommand(user.ownerId.value))
    }
}
