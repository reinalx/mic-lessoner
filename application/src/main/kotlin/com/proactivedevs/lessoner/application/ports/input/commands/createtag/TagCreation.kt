package com.proactivedevs.lessoner.application.ports.input.commands.createtag

import com.proactivedevs.lessoner.domain.tag.TagUsage

data class TagCreation(
    val usage: TagUsage,
    val recovered: Boolean,
)
