package com.proactivedevs.lessoner.users

import com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser.ConfiguredUserImportException
import com.proactivedevs.lessoner.application.ports.input.commands.importconfigureduser.ConfiguredUserVariable
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.user.NewPassword

object UsersMessages {
    fun of(
        failure: FunctionalException,
        username: String,
    ): String =
        when (failure.code) {
            ErrorCode.USER_NOT_FOUND.code -> "No existe el usuario $username."
            ErrorCode.USERNAME_IN_USE.code -> "Ya existe el usuario $username."
            ErrorCode.INVALID_NEW_PASSWORD.code ->
                "La contraseña debe tener al menos ${NewPassword.MIN_LENGTH} caracteres " +
                    "y como mucho ${NewPassword.MAX_BYTES} bytes."
            else -> "No se ha podido completar: ${failure.message}"
        }

    fun of(failure: Throwable): String {
        val causes = generateSequence(failure) { it.cause }
        return when (val importFailure = causes.filterIsInstance<ConfiguredUserImportException>().firstOrNull()) {
            is ConfiguredUserImportException.InvalidConfiguration ->
                "Faltan o no son válidas: ${importFailure.variables.joinToString { it.environmentName }}."

            is ConfiguredUserImportException.OrphanedRecords ->
                "Hay registros anteriores y ningún usuario. Define una vez " +
                    "${ConfiguredUserVariable.entries.joinToString { it.environmentName }} para recuperarlos."

            null -> "No se ha podido completar: ${causes.last().message}"
        }
    }
}
