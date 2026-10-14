package com.proactivedevs.lessoner.auth

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component

@Component
class SecurityContextCurrentOwner : CurrentOwner {
    override fun get(): OwnerId {
        val principal = SecurityContextHolder.getContext().authentication?.principal
        return (principal as? OwnerPrincipal)?.let { OwnerId(it.ownerId) }
            ?: throw FunctionalException(ErrorCode.UNAUTHENTICATED)
    }
}
