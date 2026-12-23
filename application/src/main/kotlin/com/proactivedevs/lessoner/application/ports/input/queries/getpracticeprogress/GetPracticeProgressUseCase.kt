package com.proactivedevs.lessoner.application.ports.input.queries.getpracticeprogress

import com.proactivedevs.lessoner.application.readmodels.practice.PracticeProgress

interface GetPracticeProgressUseCase {
    fun execute(query: GetPracticeProgressQuery): PracticeProgress
}
