package com.proactivedevs.lessoner.auth

import java.io.Serializable
import java.security.Principal
import java.util.UUID

data class OwnerPrincipal(
    val ownerId: UUID,
) : Principal,
    Serializable {
    override fun getName(): String = this.ownerId.toString()

    companion object {
        private const val serialVersionUID: Long = 4318254409127724801L
    }
}
