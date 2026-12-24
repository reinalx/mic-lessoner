package com.proactivedevs.lessoner.users

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class UsersCommandTest {
    @Test
    fun givenEveryAction_whenParse_thenReturnsIt() {
        assertThat(UsersCommand.parse(listOf("list"))).isEqualTo(UsersCommand.ListAll)
        assertThat(UsersCommand.parse(listOf("add", "ana"))).isEqualTo(UsersCommand.Add("ana"))
        assertThat(UsersCommand.parse(listOf("set-password", "ana"))).isEqualTo(UsersCommand.SetPassword("ana"))
        assertThat(UsersCommand.parse(listOf("deactivate", "ana"))).isEqualTo(UsersCommand.Deactivate("ana"))
        assertThat(UsersCommand.parse(listOf("reactivate", "ana"))).isEqualTo(UsersCommand.Reactivate("ana"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "add", "list ana", "add ana secret-password", "delete ana"])
    fun givenWrongUsage_whenParse_thenReturnsNull(line: String) {
        assertThat(UsersCommand.parse(line.split(" ").filter { it.isNotEmpty() })).isNull()
    }
}
