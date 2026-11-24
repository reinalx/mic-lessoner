package com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries

interface CountPendingEntriesUseCase {
    fun execute(query: CountPendingEntriesQuery): Long
}
