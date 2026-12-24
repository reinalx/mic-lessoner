package com.proactivedevs.lessoner.users

import com.proactivedevs.lessoner.application.ports.input.commands.changepassword.ChangePasswordCommand
import com.proactivedevs.lessoner.application.ports.input.commands.changepassword.ChangePasswordUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.createuser.CreateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.createuser.CreateUserUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser.DeactivateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.deactivateuser.DeactivateUserUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.reactivateuser.ReactivateUserCommand
import com.proactivedevs.lessoner.application.ports.input.commands.reactivateuser.ReactivateUserUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.listusers.ListUsersQuery
import com.proactivedevs.lessoner.application.ports.input.queries.listusers.ListUsersUseCase
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Component
import java.io.PrintStream
import java.time.LocalDate
import java.time.ZoneOffset

@Component
class UsersCommandLine(
    private val configuredUserImport: ConfiguredUserImport,
    private val createUserUseCase: CreateUserUseCase,
    private val changePasswordUseCase: ChangePasswordUseCase,
    private val deactivateUserUseCase: DeactivateUserUseCase,
    private val reactivateUserUseCase: ReactivateUserUseCase,
    private val listUsersUseCase: ListUsersUseCase,
) {
    fun run(
        command: UsersCommand,
        passwordPrompt: PasswordPrompt,
        out: PrintStream,
        err: PrintStream,
    ): Int {
        this.configuredUserImport.run()
        return when (command) {
            UsersCommand.ListAll -> list(out)

            is UsersCommand.Add -> add(command.username, passwordPrompt, out, err)

            is UsersCommand.SetPassword ->
                withUser(command.username, "Contraseña cambiada", out, err) { username ->
                    val password = passwordPrompt.ask() ?: return mismatch(err)
                    this.changePasswordUseCase.execute(ChangePasswordCommand(username, password))
                }

            is UsersCommand.Deactivate ->
                withUser(command.username, "Usuario desactivado", out, err) {
                    this.deactivateUserUseCase.execute(DeactivateUserCommand(it))
                }

            is UsersCommand.Reactivate ->
                withUser(command.username, "Usuario reactivado", out, err) {
                    this.reactivateUserUseCase.execute(ReactivateUserCommand(it))
                }
        }
    }

    private fun list(out: PrintStream): Int {
        this.listUsersUseCase.execute(ListUsersQuery).forEach {
            val status = if (it.active) "activo" else "desactivado"
            out.println("${it.username.value}\t$status\t${LocalDate.ofInstant(it.createdAt, ZoneOffset.UTC)}")
        }
        return SUCCESS
    }

    private fun add(
        username: String,
        passwordPrompt: PasswordPrompt,
        out: PrintStream,
        err: PrintStream,
    ): Int {
        if (Username.ofOrNull(username) == null) {
            err.println("El nombre de usuario debe tener entre 1 y ${Username.MAX_LENGTH} caracteres.")
            return FAILURE
        }
        return withUser(username, "Usuario creado", out, err) {
            val password = passwordPrompt.ask() ?: return mismatch(err)
            this.createUserUseCase.execute(CreateUserCommand(it, password))
        }
    }

    private inline fun withUser(
        username: String,
        done: String,
        out: PrintStream,
        err: PrintStream,
        action: (String) -> Unit,
    ): Int {
        val name = Username.ofOrNull(username)?.value ?: username
        return try {
            action(username)
            out.println("$done: $name")
            SUCCESS
        } catch (failure: FunctionalException) {
            err.println(UsersMessages.of(failure, name))
            FAILURE
        }
    }

    private fun mismatch(err: PrintStream): Int {
        err.println("Las contraseñas no coinciden. No se ha cambiado nada.")
        return FAILURE
    }

    companion object {
        const val SUCCESS = 0
        const val FAILURE = 1
        const val WRONG_USAGE = 2
    }
}
