package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.application.readmodels.user.UserSummary
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.user.User
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.UserMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.UserJpaRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Repository
import java.time.Clock

@Repository
class UserPostgresqlAdapter(
    private val jpaRepository: UserJpaRepository,
    private val mapper: UserMapper,
    private val clock: Clock,
) : UserRepository {
    override fun find(username: Username): User? =
        this.jpaRepository.findByUsername(username.value)?.let(this.mapper::toDomain)

    override fun findAll(): List<UserSummary> =
        this.jpaRepository.findAllByOrderByUsername().map(this.mapper::toSummary)

    override fun add(user: User) {
        val inserted =
            this.jpaRepository.insertIfAbsent(
                user.ownerId.value,
                user.username.value,
                user.passwordHash.value,
                user.active,
                this.clock.instant(),
            )
        if (inserted == 0) throw FunctionalException(ErrorCode.USERNAME_IN_USE)
    }

    override fun save(user: User) {
        val db = checkNotNull(this.jpaRepository.findByIdOrNull(user.ownerId.value))
        db.passwordHash = user.passwordHash.value
        db.active = user.active
        db.updatedAt = this.clock.instant()
        this.jpaRepository.save(db)
    }

    override fun isEmpty(): Boolean = this.jpaRepository.count() == 0L
}
