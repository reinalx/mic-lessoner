package com.proactivedevs.lessoner.application.ports.input.commands.changepassword

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import com.proactivedevs.lessoner.application.ports.output.user.PasswordHasher
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.user.NewPassword
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ChangePasswordHandler(
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val loginAttemptsRepository: LoginAttemptsRepository,
    private val sessionStore: SessionStore,
) : ChangePasswordUseCase {
    @Transactional
    override fun execute(command: ChangePasswordCommand) {
        val username = Username.ofOrNull(command.username) ?: throw FunctionalException(ErrorCode.USER_NOT_FOUND)
        val attempts = this.loginAttemptsRepository.lockFor(username)
        val user = this.userRepository.find(username) ?: throw FunctionalException(ErrorCode.USER_NOT_FOUND)
        val passwordHash = this.passwordHasher.hash(NewPassword.of(command.password))

        this.userRepository.save(user.changePassword(passwordHash))
        this.loginAttemptsRepository.save(attempts.registerSuccess())
        this.sessionStore.closeAllOf(user.ownerId)
    }
}
