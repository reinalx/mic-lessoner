package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.application.readmodels.user.UserSummary
import com.proactivedevs.lessoner.domain.user.User
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.UserDb
import org.mapstruct.Mapper

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
interface UserMapper {
    fun toDomain(db: UserDb): User

    fun toSummary(db: UserDb): UserSummary
}
