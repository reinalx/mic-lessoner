package com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest

import com.proactivedevs.lessoner.domain.practice.PracticeTest

interface GetPracticeTestUseCase {
    fun execute(query: GetPracticeTestQuery): PracticeTest
}
