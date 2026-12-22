package com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion

import com.proactivedevs.lessoner.domain.practice.AnswerOutcome

interface AnswerPracticeQuestionUseCase {
    fun execute(command: AnswerPracticeQuestionCommand): AnswerOutcome
}
