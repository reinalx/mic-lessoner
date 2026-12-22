package com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest

import com.proactivedevs.lessoner.domain.practice.PracticeTest

interface AbandonPracticeTestUseCase {
    fun execute(command: AbandonPracticeTestCommand): PracticeTest
}
