package com.proactivedevs.lessoner.application.ports.output.auth

import com.proactivedevs.lessoner.domain.owner.OwnerId

interface AuthSession {
    fun start(ownerId: OwnerId)

    fun end()
}
