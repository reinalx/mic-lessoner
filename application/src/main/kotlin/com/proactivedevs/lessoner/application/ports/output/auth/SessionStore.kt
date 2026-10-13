package com.proactivedevs.lessoner.application.ports.output.auth

interface SessionStore {
    fun closeAll(): Int
}
