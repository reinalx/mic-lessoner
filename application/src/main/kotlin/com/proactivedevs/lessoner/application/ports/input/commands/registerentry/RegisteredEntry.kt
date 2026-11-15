package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry

data class RegisteredEntry(
    val entry: TaggedEntry,
    val replayed: Boolean,
)
