package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.domain.auth.LoginAttempts
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.LoginAttemptsMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.LoginAttemptsJpaRepository
import org.springframework.stereotype.Repository
import java.time.Clock

@Repository
class LoginAttemptsPostgresqlAdapter(
    private val jpaRepository: LoginAttemptsJpaRepository,
    private val mapper: LoginAttemptsMapper,
    private val clock: Clock,
) : LoginAttemptsRepository {
    override fun lockFor(username: Username): LoginAttempts {
        this.jpaRepository.insertIfAbsent(username.value)
        val locked = checkNotNull(this.jpaRepository.findForUpdate(username.value))
        return this.mapper.toDomain(locked)
    }

    override fun save(attempts: LoginAttempts) {
        val db = this.mapper.toDb(attempts).also { it.updatedAt = this.clock.instant() }
        this.jpaRepository.save(db)
    }
}
