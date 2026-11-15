package com.proactivedevs.lessoner.application.ports.input.queries.getclasssessionsummary

import com.proactivedevs.lessoner.domain.classsession.ClassSessionSummary

interface GetClassSessionSummaryUseCase {
    fun execute(query: GetClassSessionSummaryQuery): ClassSessionSummary
}
