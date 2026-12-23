package com.proactivedevs.lessoner.application.ports.input.queries.listpracticetests

import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestList

interface ListPracticeTestsUseCase {
    fun execute(query: ListPracticeTestsQuery): PracticeTestList
}
