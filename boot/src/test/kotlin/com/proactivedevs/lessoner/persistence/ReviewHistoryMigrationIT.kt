package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.config.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.PostgreSQLContainer
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

@IntegrationTest
class ReviewHistoryMigrationIT {
    @Autowired
    private lateinit var container: PostgreSQLContainer<*>

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val owner = UUID.randomUUID()
    private lateinit var database: JdbcTemplate
    private var position = 0

    private class Given(
        val grade: String,
        val day: Int,
        val isNew: Boolean = false,
        val masters: Boolean = false,
    )

    private fun dataSource(): DriverManagerDataSource {
        this.jdbcTemplate.execute("drop database if exists review_history")
        this.jdbcTemplate.execute("create database review_history")
        val url = this.container.jdbcUrl.replace("/${this.container.databaseName}", "/review_history")
        return DriverManagerDataSource(url, this.container.username, this.container.password)
    }

    private fun flyway(
        dataSource: DriverManagerDataSource,
        target: String,
    ) = Flyway
        .configure()
        .dataSource(dataSource)
        .schemas("lessoner")
        .defaultSchema("lessoner")
        .target(target)
        .load()

    private fun day(day: Int): Timestamp =
        Timestamp.from(
            Instant.parse("2026-12-01T10:00:00Z").plusSeconds(
                86_400L * day,
            ),
        )

    private fun entry(
        mastered: Boolean,
        lapses: Int,
        vararg answers: Given,
        deleted: Boolean = false,
    ): UUID {
        val id = UUID.randomUUID()
        this.database.update(
            "insert into lessoner.entry (id, owner_id, type, original_text, corrected_text, occurred_at, " +
                "created_at, updated_at, idempotency_key, request_fingerprint, deleted_at) " +
                "values (?, ?, 'ERROR', 'a', 'b', now(), now(), now(), ?, repeat('a', 64), ?)",
            id,
            this.owner,
            UUID.randomUUID(),
            day(0).takeIf { deleted },
        )
        this.database.update(
            "insert into lessoner.review_item (entry_id, owner_id, level, mastered, reviewed_at, due_at, lapses) " +
                "values (?, ?, 1, ?, ?, ?, ?)",
            id,
            this.owner,
            mastered,
            day(20),
            day(21),
            lapses,
        )
        answers.forEach { answer(id, it) }
        return id
    }

    private fun answer(
        entryId: UUID,
        given: Given,
    ) {
        val testId = UUID.randomUUID()
        this.database.update(
            "insert into lessoner.practice_test (id, owner_id, started_at, questions, answered, ended_at, outcome) " +
                "values (?, ?, ?, 1, 1, ?, 'COMPLETED')",
            testId,
            this.owner,
            day(given.day),
            day(given.day),
        )
        this.database.update(
            "insert into lessoner.practice_question (id, test_id, position, entry_id, entry_type, original_text, " +
                "corrected_text, exercise, state, grade, elapsed_ms, answered_at, level_before, mastered_before, " +
                "level_after, mastered_after) " +
                "values (?, ?, ?, ?, 'ERROR', 'a', 'b', '{}'::jsonb, 'ANSWERED', ?, 1000, ?, ?, ?, 1, ?)",
            UUID.randomUUID(),
            testId,
            ++this.position,
            entryId,
            given.grade,
            day(given.day),
            if (given.isNew) null else 1,
            if (given.isNew) null else false,
            given.masters,
        )
    }

    private fun state(entryId: UUID): Pair<Int, Instant?> =
        this.database
            .queryForMap("select hits, mastered_at from lessoner.review_item where entry_id = ?", entryId)
            .let { (it["hits"] as Int) to (it["mastered_at"] as Timestamp?)?.toInstant() }

    @Test
    fun givenPreviousAnswers_whenMigrating_thenHitsAndMasteredAtAreFilled() {
        val dataSource = dataSource()
        flyway(dataSource, "202612221000").migrate()
        this.database = JdbcTemplate(dataSource)
        val failed =
            entry(false, 1, Given("CORRECT", 1, isNew = true), Given("CORRECT_WITH_HINT", 2), Given("WRONG", 3))
        val edited =
            entry(false, 0, Given("CORRECT", 1, isNew = true), Given("CORRECT", 2), Given("CORRECT", 5, isNew = true))
        val mastered =
            entry(true, 0, Given("CORRECT", 1, isNew = true), Given("CORRECT", 2, masters = true), Given("CORRECT", 9))
        val failedAfterMastering =
            entry(false, 1, Given("CORRECT", 1, isNew = true), Given("CORRECT", 2, masters = true), Given("WRONG", 3))
        val masteredAgain =
            entry(
                true,
                1,
                Given("CORRECT", 1, isNew = true, masters = false),
                Given("CORRECT", 2, masters = true),
                Given("WRONG", 3),
                Given("CORRECT", 7, masters = true),
            )
        val deleted = entry(false, 0, Given("CORRECT", 1, isNew = true), deleted = true)
        val withoutAnswers = entry(true, 0)

        flyway(dataSource, "latest").migrate()

        assertThat(state(failed)).isEqualTo(2 to null)
        assertThat(state(edited)).isEqualTo(1 to null)
        assertThat(state(mastered)).isEqualTo(3 to day(2).toInstant())
        assertThat(state(failedAfterMastering)).isEqualTo(2 to null)
        assertThat(state(masteredAgain)).isEqualTo(3 to day(7).toInstant())
        assertThat(state(deleted)).isEqualTo(1 to null)
        assertThat(state(withoutAnswers)).isEqualTo(0 to day(20).toInstant())
        assertThatThrownBy { this.database.update("update lessoner.review_item set mastered = true") }
            .isInstanceOf(DataIntegrityViolationException::class.java)
    }
}
