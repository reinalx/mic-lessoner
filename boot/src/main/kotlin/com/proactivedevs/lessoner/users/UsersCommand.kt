package com.proactivedevs.lessoner.users

sealed interface UsersCommand {
    data object ListAll : UsersCommand

    data class Add(
        val username: String,
    ) : UsersCommand

    data class SetPassword(
        val username: String,
    ) : UsersCommand

    data class Deactivate(
        val username: String,
    ) : UsersCommand

    data class Reactivate(
        val username: String,
    ) : UsersCommand

    companion object {
        val USAGE =
            """
            Uso: users <acción>
              users list
              users add <usuario>
              users set-password <usuario>
              users deactivate <usuario>
              users reactivate <usuario>
            La contraseña se pide por la entrada estándar.
            """.trimIndent()

        private val ACTIONS_ON_A_USER: Map<String, (String) -> UsersCommand> =
            mapOf(
                "add" to ::Add,
                "set-password" to ::SetPassword,
                "deactivate" to ::Deactivate,
                "reactivate" to ::Reactivate,
            )

        fun parse(args: List<String>): UsersCommand? =
            when (args.size) {
                1 -> ListAll.takeIf { args.single() == "list" }
                2 -> ACTIONS_ON_A_USER[args.first()]?.invoke(args.last())
                else -> null
            }
    }
}
