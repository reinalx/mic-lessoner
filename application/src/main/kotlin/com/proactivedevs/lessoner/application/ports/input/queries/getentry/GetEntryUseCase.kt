package com.proactivedevs.lessoner.application.ports.input.queries.getentry

import com.proactivedevs.lessoner.application.readmodels.entry.EntryDetail

interface GetEntryUseCase {
    fun execute(query: GetEntryQuery): EntryDetail
}
