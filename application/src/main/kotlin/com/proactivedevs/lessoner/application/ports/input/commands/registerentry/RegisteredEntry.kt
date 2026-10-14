package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.domain.entry.Entry

data class RegisteredEntry(
    val entry: Entry,
    val replayed: Boolean,
)
