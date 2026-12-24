package com.proactivedevs.lessoner.users

import com.proactivedevs.lessoner.application.ports.input.commands.changepassword.ChangePasswordCommand
import com.proactivedevs.lessoner.application.ports.input.commands.changepassword.ChangePasswordUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.createuser.CreateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.createuser.CreateUserUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser.DeactivateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser.DeactivateUserUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser.ConfiguredUserImportException
import com.proactivedevs.lessoner.application.ports.input.commands.reactivateuser.ReactivateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.reactivateuser.ReactivateUserUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listusers.ListUsersQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listusers.ListUsersUseCase
import com.proactivedevs.lessoner.application.readmodels.user.UserSummary
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.time.Instant

class UsersCommandLineTest {
    private val configuredUserImport = mockk<ConfiguredUserImport>(relaxed = true)
    private val createUser = mockk<CreateUserUseCase>(relaxed = true)
    private val changePassword = mockk<ChangePasswordUseCase>(relaxed = true)
    private val deactivateUser = mockk<DeactivateUserUseCase>(relaxed = true)
    private val reactivateUser = mockk<ReactivateUserUseCase>(relaxed = true)
    private val listUsers = mockk<ListUsersUseCase>()
    private val commandLine =
        UsersCommandLine(
            this.configuredUserImport,
            this.createUser,
            this.changePassword,
            this.deactivateUser,
            this.reactivateUser,
            this.listUsers,
        )
    private val out = ByteArrayOutputStream()
    private val err = ByteArrayOutputStream()
    private val piped = PasswordPrompt(null) { PASSWORD }

    @Test
    fun givenAdd_whenRun_thenImportsFirstAndCreatesTheUser() {
        assertThat(run(UsersCommand.Add("Ana"))).isZero()

        verifyOrder {
            configuredUserImport.run()
            createUser.execute(CreateUserCommand("Ana", PASSWORD))
        }
        assertThat(this.out.toString()).contains("Usuario creado: ana").doesNotContain(PASSWORD)
    }

    @Test
    fun givenTheOtherActions_whenRun_thenCallTheirUseCases() {
        assertThat(run(UsersCommand.SetPassword("ana"))).isZero()
        assertThat(run(UsersCommand.Deactivate("ana"))).isZero()
        assertThat(run(UsersCommand.Reactivate("ana"))).isZero()

        verify { changePassword.execute(ChangePasswordCommand("ana", PASSWORD)) }
        verify { deactivateUser.execute(DeactivateUserCommand("ana")) }
        verify { reactivateUser.execute(ReactivateUserCommand("ana")) }
        assertThat(this.out.toString() + this.err.toString()).doesNotContain(PASSWORD)
    }

    @Test
    fun givenUsers_whenList_thenWritesNameStatusAndDate() {
        val createdAt = Instant.parse("2026-12-24T10:00:00Z")
        every { listUsers.execute(ListUsersQuery) } returns
            listOf(
                UserSummary(Username.of("ana"), false, createdAt),
                UserSummary(Username.of("luis"), true, createdAt),
            )

        assertThat(run(UsersCommand.ListAll)).isZero()

        assertThat(this.out.toString().lines())
            .containsExactly("ana\tdesactivado\t2026-12-24", "luis\tactivo\t2026-12-24", "")
    }

    @Test
    fun givenUnknownUser_whenDeactivate_thenExitsWithOneAndExplainsIt() {
        every { deactivateUser.execute(any()) } throws FunctionalException(ErrorCode.USER_NOT_FOUND)

        assertThat(run(UsersCommand.Deactivate("nadie"))).isEqualTo(1)

        assertThat(this.err.toString()).contains("No existe el usuario nadie")
        assertThat(this.out.size()).isZero()
    }

    @Test
    fun givenShortPassword_whenAdd_thenExitsWithOneNamingTheMinimum() {
        every { createUser.execute(any()) } throws FunctionalException(ErrorCode.INVALID_NEW_PASSWORD)

        assertThat(run(UsersCommand.Add("ana"))).isEqualTo(1)

        assertThat(this.err.toString()).contains("al menos 8 caracteres")
    }

    @Test
    fun givenDifferentPasswords_whenAddOrSetPassword_thenExitsWithOneAndChangesNothing() {
        listOf(UsersCommand.Add("ana"), UsersCommand.SetPassword("ana")).forEach { command ->
            val typed = mutableListOf("secret-password", "another-password").iterator()

            assertThat(run(command, PasswordPrompt({ typed.next() }) { null })).isEqualTo(1)
        }

        verify(exactly = 0) { createUser.execute(any()) }
        verify(exactly = 0) { changePassword.execute(any()) }
        assertThat(this.err.toString()).contains("no coinciden")
    }

    @Test
    fun givenTooLongName_whenAdd_thenExitsWithOneWithoutCreatingIt() {
        assertThat(run(UsersCommand.Add("a".repeat(101)))).isEqualTo(1)

        verify(exactly = 0) { createUser.execute(any()) }
    }

    @Test
    fun givenImportFailure_whenDescribed_thenNamesTheVariables() {
        val failure = IllegalStateException(ConfiguredUserImportException.OrphanedRecords())

        assertThat(UsersMessages.of(failure))
            .contains("LESSONER_AUTH_USERNAME", "LESSONER_AUTH_PASSWORD_HASH", "LESSONER_AUTH_OWNER_ID")
    }

    private fun run(
        command: UsersCommand,
        prompt: PasswordPrompt = this.piped,
    ): Int = this.commandLine.run(command, prompt, PrintStream(this.out, true), PrintStream(this.err, true))

    private companion object {
        const val PASSWORD = "secret-password"
    }
}
