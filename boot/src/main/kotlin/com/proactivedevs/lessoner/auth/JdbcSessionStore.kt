package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

@Component
class JdbcSessionStore(
    private val jdbcTemplate: JdbcTemplate,
    @Value("\${spring.session.jdbc.table-name}") private val tableName: String,
) : SessionStore {
    override fun closeAllOf(ownerId: OwnerId): Int =
        this.jdbcTemplate.update(
            "DELETE FROM ${this.tableName} WHERE principal_name = ?",
            ownerId.value.toString(),
        )
}
