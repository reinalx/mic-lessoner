package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PasswordFingerprintDb
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface PasswordFingerprintJpaRepository : JpaRepository<PasswordFingerprintDb, UUID>
