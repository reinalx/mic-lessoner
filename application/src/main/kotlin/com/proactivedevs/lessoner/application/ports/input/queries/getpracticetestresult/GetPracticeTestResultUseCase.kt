package com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult

import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestResultDetail

interface GetPracticeTestResultUseCase {
    fun execute(query: GetPracticeTestResultQuery): PracticeTestResultDetail
}
