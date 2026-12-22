package com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest

import com.proactivedevs.lessoner.domain.practice.PracticeTest

/** [created] is false when the review was already in progress. */
data class StartedPracticeTest(
    val test: PracticeTest,
    val created: Boolean,
)
