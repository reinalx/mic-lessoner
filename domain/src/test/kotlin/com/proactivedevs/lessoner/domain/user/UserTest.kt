package com.proactivedevs.lessoner.domain.user

import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test

class UserTest {
    private val user = Instancio.create(User::class.java)

    @Test
    fun givenUser_whenChangePassword_thenKeepsOwnerAndUsername() {
        val hash = Instancio.create(PasswordHash::class.java)

        val changed = this.user.changePassword(hash)

        assertThat(changed).isEqualTo(this.user.copy(passwordHash = hash))
    }

    @Test
    fun givenUser_whenDeactivateTwice_thenStaysInactive() {
        assertThat(this.user.deactivate().deactivate()).isEqualTo(this.user.copy(active = false))
    }

    @Test
    fun givenInactiveUser_whenReactivateTwice_thenStaysActive() {
        assertThat(
            this.user
                .deactivate()
                .reactivate()
                .reactivate(),
        ).isEqualTo(this.user.copy(active = true))
    }
}
