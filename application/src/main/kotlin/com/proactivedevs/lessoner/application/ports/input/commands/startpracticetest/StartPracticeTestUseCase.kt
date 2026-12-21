package com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest

interface StartPracticeTestUseCase {
    fun execute(command: StartPracticeTestCommand): StartedPracticeTest
}
