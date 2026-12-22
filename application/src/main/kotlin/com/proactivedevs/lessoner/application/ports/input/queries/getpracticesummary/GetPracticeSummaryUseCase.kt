package com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary

import com.proactivedevs.lessoner.domain.practice.PracticeSummary

interface GetPracticeSummaryUseCase {
    fun execute(query: GetPracticeSummaryQuery): PracticeSummary
}
