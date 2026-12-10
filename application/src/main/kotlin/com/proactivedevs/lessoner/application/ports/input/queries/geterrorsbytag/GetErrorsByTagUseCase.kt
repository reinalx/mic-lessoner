package com.proactivedevs.lessoner.application.ports.input.queries.geterrorsbytag

import com.proactivedevs.lessoner.domain.metrics.ErrorsByTag

interface GetErrorsByTagUseCase {
    fun execute(query: GetErrorsByTagQuery): ErrorsByTag
}
