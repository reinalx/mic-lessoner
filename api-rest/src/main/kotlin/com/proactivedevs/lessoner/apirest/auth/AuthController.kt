package com.proactivedevs.lessoner.apirest.auth

import com.proactivedevs.lessoner.apigenerator.openapi.api.AuthApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.LoginRequestDTO
import com.proactivedevs.lessoner.application.ports.input.commands.login.LogInUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.logout.LogOutCommand
import com.proactivedevs.lessoner.application.ports.input.commands.logout.LogOutUseCase
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class AuthController(
    private val logInUseCase: LogInUseCase,
    private val logOutUseCase: LogOutUseCase,
    private val mapper: AuthRestMapper,
) : AuthApi {
    override fun logIn(loginRequestDTO: LoginRequestDTO): ResponseEntity<Unit> {
        this.logInUseCase.execute(this.mapper.toCommand(loginRequestDTO))
        return ResponseEntity.noContent().build()
    }

    override fun logOut(): ResponseEntity<Unit> {
        this.logOutUseCase.execute(LogOutCommand)
        return ResponseEntity.noContent().build()
    }

    override fun checkSession(): ResponseEntity<Unit> = ResponseEntity.noContent().build()
}
