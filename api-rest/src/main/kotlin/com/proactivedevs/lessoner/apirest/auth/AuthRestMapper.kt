package com.proactivedevs.lessoner.apirest.auth

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.LoginRequestDTO
import com.proactivedevs.lessoner.application.ports.input.commands.login.LogInCommand
import org.mapstruct.Mapper

@Mapper(componentModel = "spring")
interface AuthRestMapper {
    fun toCommand(request: LoginRequestDTO): LogInCommand
}
