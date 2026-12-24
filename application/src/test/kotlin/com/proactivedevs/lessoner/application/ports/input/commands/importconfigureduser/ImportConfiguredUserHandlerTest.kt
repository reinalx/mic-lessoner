package com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser

import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogCommand
import com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog.SeedInitialTagCatalogUseCase
import com.proactivedevs.lessoner.application.ports.output.auth.LoginAttemptsRepository
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.application.ports.output.user.UserRepository
import com.proactivedevs.lessoner.domain.user.User
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test

class ImportConfiguredUserHandlerTest {
    private val userRepository = mockk<UserRepository>(relaxed = true)
    private val tagRepository = mockk<TagRepository>()
    private val loginAttemptsRepository = mockk<LoginAttemptsRepository>(relaxed = true)
    private val seedUseCase = mockk<SeedInitialTagCatalogUseCase>(relaxed = true)
    private val handler =
        ImportConfiguredUserHandler(
            this.userRepository,
            this.tagRepository,
            this.loginAttemptsRepository,
            this.seedUseCase,
        )

    private val user = Instancio.create(User::class.java).reactivate()
    private val configured =
        ImportConfiguredUserCommand(
            this.user.username.value,
            this.user.passwordHash.value,
            this.user.ownerId.value
                .toString(),
        )
    private val nothing = ImportConfiguredUserCommand(null, "", null)

    @Test
    fun givenUsersAlready_whenExecute_thenImportsNothing() {
        every { userRepository.isEmpty() } returns false

        this.handler.execute(this.configured)

        verify(exactly = 0) { userRepository.add(any()) }
    }

    @Test
    fun givenNoUsersAndValidVariables_whenExecute_thenAddsThatUserWithItsCatalog() {
        every { userRepository.isEmpty() } returns true

        this.handler.execute(this.configured)

        verify { userRepository.add(user) }
        verify { seedUseCase.execute(SeedInitialTagCatalogCommand(user.ownerId.value)) }
    }

    @Test
    fun givenNoUsersAndIncompleteOrInvalidVariables_whenExecute_thenFailsNamingThem() {
        every { userRepository.isEmpty() } returns true

        assertThatThrownBy { handler.execute(ImportConfiguredUserCommand("ana", "plain-text", "")) }
            .hasMessage("Missing or invalid: LESSONER_AUTH_PASSWORD_HASH, LESSONER_AUTH_OWNER_ID")
        verify(exactly = 0) { userRepository.add(any()) }
    }

    @Test
    fun givenNoUsersNoVariablesAndNoRecords_whenExecute_thenStartsWithoutUsers() {
        every { userRepository.isEmpty() } returns true
        every { tagRepository.hasAnyInitialCatalog() } returns false

        this.handler.execute(this.nothing)

        verify(exactly = 0) { userRepository.add(any()) }
    }

    @Test
    fun givenNoUsersNoVariablesAndOldRecords_whenExecute_thenFails() {
        every { userRepository.isEmpty() } returns true
        every { tagRepository.hasAnyInitialCatalog() } returns true

        assertThatThrownBy { handler.execute(nothing) }
            .isInstanceOf(ConfiguredUserImportException.OrphanedRecords::class.java)
    }
}
