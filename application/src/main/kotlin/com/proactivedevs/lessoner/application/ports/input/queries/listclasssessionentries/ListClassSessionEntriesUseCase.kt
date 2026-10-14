package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries

import com.proactivedevs.lessoner.application.readmodels.classsession.ClassSessionEntries

interface ListClassSessionEntriesUseCase {
    fun execute(query: ListClassSessionEntriesQuery): ClassSessionEntries
}
