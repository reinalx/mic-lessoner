package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.LoginAttemptsDb
import org.mapstruct.Mapper
import org.mapstruct.Mapping

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
interface LoginAttemptsMapper {
    @Mapping(target = "updatedAt", ignore = true)
    fun toDb(attempts: LoginAttempts): LoginAttemptsDb

    fun toDomain(db: LoginAttemptsDb): LoginAttempts
}
