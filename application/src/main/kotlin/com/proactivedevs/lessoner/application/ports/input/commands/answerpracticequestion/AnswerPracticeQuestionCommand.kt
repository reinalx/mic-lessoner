package com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion

import com.proactivedevs.lessoner.domain.practice.Step
import java.time.Duration
import java.util.UUID

data class AnswerPracticeQuestionCommand(
    val testId: UUID,
    val questionId: UUID,
    val step: Step,
    val response: List<String>,
    val elapsed: Duration,
)
