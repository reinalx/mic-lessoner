package com.proactivedevs.lessoner.application.ports.output.auth

import com.proactivedevs.lessoner.domain.owner.OwnerId

interface SessionStore {
    fun closeAllOf(ownerId: OwnerId): Int
}
