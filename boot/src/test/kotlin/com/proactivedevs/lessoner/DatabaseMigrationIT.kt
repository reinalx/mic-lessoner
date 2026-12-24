package com.proactivedevs.lessoner

import com.proactivedevs.lessoner.config.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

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

    @Test
    fun startup_addsTheEntryTypeColumnDefaultingToError() {
        // When
        val column =
            this.jdbcTemplate.queryForMap(
                "select column_default, is_nullable from information_schema.columns " +
                    "where table_schema = 'lessoner' and table_name = 'entry' and column_name = 'type'",
            )

        // Then
        assertThat(column["column_default"].toString()).startsWith("'ERROR'")
        assertThat(column["is_nullable"]).isEqualTo("NO")
    }

    @Test
    fun startup_rejectsAnUnknownEntryType() {
        // When
        val constraint =
            this.jdbcTemplate.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint where conname = 'ck_entry_type'",
                String::class.java,
            )

        // Then
        assertThat(constraint).contains("ERROR").contains("IMPROVEMENT")
    }

    @Test
    fun startup_replacesThePasswordFingerprintWithTheUserTable() {
        // When
        val tables =
            this.jdbcTemplate.queryForList(
                "select table_name from information_schema.tables where table_schema = 'lessoner'",
                String::class.java,
            )

        // Then
        assertThat(tables).contains("app_user").doesNotContain("password_fingerprint")
    }
}
