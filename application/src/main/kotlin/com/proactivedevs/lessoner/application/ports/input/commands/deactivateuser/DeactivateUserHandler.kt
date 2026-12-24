package com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class DeactivateUserHandler(
    private val userRepository: UserRepository,
    private val loginAttemptsRepository: LoginAttemptsRepository,
    private val sessionStore: SessionStore,
) : DeactivateUserUseCase {
    @Transactional
    override fun execute(command: DeactivateUserCommand) {
        val username = Username.ofOrNull(command.username) ?: throw FunctionalException(ErrorCode.USER_NOT_FOUND)
        this.loginAttemptsRepository.lockFor(username)
        val user = this.userRepository.find(username) ?: throw FunctionalException(ErrorCode.USER_NOT_FOUND)

        this.userRepository.save(user.deactivate())
        this.sessionStore.closeAllOf(user.ownerId)
    }
}
