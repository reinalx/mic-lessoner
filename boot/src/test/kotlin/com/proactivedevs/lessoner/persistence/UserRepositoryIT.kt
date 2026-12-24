package com.proactivedevs.lessoner.persistence

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.config.IntegrationTest
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.user.User
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.collections.List

@IntegrationTest
class UserRepositoryIT {
    @Autowired
    private lateinit var repository: UserRepository

    @Autowired
    private lateinit var tagRepository: TagRepository

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private val suffix = UUID.randomUUID()

    private fun user(name: String = "it") =
        Instancio.create(User::class.java).copy(username = Username.of("$name-$suffix"), active = true)

    private fun <T> inTransaction(action: () -> T): T? = this.transactionTemplate.execute { action() }

    @Test
    fun givenAddedUser_whenFindAndSave_thenReadsItBack() {
        val user = user()
        inTransaction { this.repository.add(user) }

        assertThat(this.repository.find(user.username)).isEqualTo(user)
        assertThat(this.repository.isEmpty()).isFalse()

        inTransaction { this.repository.save(user.deactivate()) }

        assertThat(this.repository.find(user.username)).isEqualTo(user.deactivate())
    }

    @Test
    fun givenSeveralUsers_whenFindAll_thenSortsThemByUsername() {
        listOf(user("c"), user("a"), user("b")).forEach { inTransaction { this.repository.add(it) } }

        val names =
            this.repository
                .findAll()
                .map { it.username.value }
                .filter { it.endsWith("$suffix") }

        assertThat(names).containsExactly("a-$suffix", "b-$suffix", "c-$suffix")
    }

    @Test
    fun givenTheSameNameTwiceAtOnce_whenAdd_thenOnlyOneIsStored() {
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val calls =
            List(2) {
                executor.submit(
                    Callable {
                        val user = user()
                        start.await()
                        runCatching { inTransaction { repository.add(user) } }
                    },
                )
            }
        start.countDown()

        val results = calls.map { it.get() }
        executor.shutdown()

        assertThat(results.count { it.isSuccess }).isEqualTo(1)
        assertThat(results.mapNotNull { it.exceptionOrNull() })
            .singleElement()
            .extracting("code")
            .isEqualTo(ErrorCode.USERNAME_IN_USE.code)
    }

    @Test
    fun givenNoCatalogRows_whenHasAnyInitialCatalog_thenFalseUntilOneIsClaimed() {
        this.transactionTemplate.executeWithoutResult { status ->
            this.jdbcTemplate.update("delete from lessoner.tag_catalog_seed")

            assertThat(this.tagRepository.hasAnyInitialCatalog()).isFalse()
            this.tagRepository.claimInitialCatalog(OwnerId(UUID.randomUUID()), Instant.EPOCH)
            assertThat(this.tagRepository.hasAnyInitialCatalog()).isTrue()
            status.setRollbackOnly()
        }
    }
}
