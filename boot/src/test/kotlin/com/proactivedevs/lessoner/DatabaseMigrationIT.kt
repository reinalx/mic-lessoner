package com.proactivedevs.lessoner

import com.proactivedevs.lessoner.config.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

/**
 * The schema is owned by Flyway: it is created on start-up and every migration is applied.
 */
@IntegrationTest
class DatabaseMigrationIT {
    @Autowired
    private lateinit var flyway: Flyway

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @Test
    fun startup_createsLessonerSchemaWithFlywayHistory() {
        // When
        val historyTables =
            this.jdbcTemplate.queryForObject(
                "select count(*) from information_schema.tables " +
                    "where table_schema = 'lessoner' and table_name = 'flyway_schema_history'",
                Int::class.java,
            )

        // Then
        assertThat(historyTables).isEqualTo(1)
    }

    @Test
    fun startup_leavesNoPendingMigrations() {
        // When
        val pending = this.flyway.info().pending()

        // Then
        assertThat(pending).isEmpty()
    }
}
