package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.auth.SessionStore
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

@Component
class JdbcSessionStore(
    private val jdbcTemplate: JdbcTemplate,
    @Value("\${spring.session.jdbc.table-name}") private val tableName: String,
) : SessionStore {
    override fun closeAll(): Int = this.jdbcTemplate.update("DELETE FROM ${this.tableName}")
}
