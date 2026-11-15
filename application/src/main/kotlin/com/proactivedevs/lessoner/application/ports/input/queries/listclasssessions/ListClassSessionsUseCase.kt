package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessions

import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionList

interface ListClassSessionsUseCase {
    fun execute(query: ListClassSessionsQuery): ClassSessionList
}
