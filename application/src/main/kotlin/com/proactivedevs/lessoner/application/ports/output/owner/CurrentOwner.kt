package com.proactivedevs.lessoner.application.ports.output.owner

import com.proactivedevs.lessoner.domain.owner.OwnerId

interface CurrentOwner {
    fun get(): OwnerId
}
