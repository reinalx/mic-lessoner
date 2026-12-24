package com.proactivedevs.lessoner.application.ports.input.commands.reactivateuser

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ReactivateUserHandler(
    private val userRepository: UserRepository,
    private val loginAttemptsRepository: LoginAttemptsRepository,
) : ReactivateUserUseCase {
    @Transactional
    override fun execute(command: ReactivateUserCommand) {
        val username = Username.ofOrNull(command.username) ?: throw FunctionalException(ErrorCode.USER_NOT_FOUND)
        val attempts = this.loginAttemptsRepository.lockFor(username)
        val user = this.userRepository.find(username) ?: throw FunctionalException(ErrorCode.USER_NOT_FOUND)

        this.userRepository.save(user.reactivate())
        this.loginAttemptsRepository.save(attempts.registerSuccess())
    }
}
