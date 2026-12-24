package com.proactivedevs.lessoner.auth

import org.springframework.boot.context.properties.ConfigurationProperties

/** Only used to import the single user of earlier versions; validated by the import itself. */
@ConfigurationProperties("lessoner.auth")
data class AuthProperties(
    val username: String?,
    val passwordHash: String?,
    val ownerId: String?,
) {
    override fun toString(): String = "AuthProperties(username=$username, ownerId=$ownerId)"
}
