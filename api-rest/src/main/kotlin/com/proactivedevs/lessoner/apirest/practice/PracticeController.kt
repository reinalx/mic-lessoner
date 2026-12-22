package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.apigenerator.openapi.api.PracticeApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryDTO
import com.proactivedevs.lessoner.apirest.parameters.regionZone
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryUseCase
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class PracticeController(
    private val getPracticeSummaryUseCase: GetPracticeSummaryUseCase,
    private val mapper: PracticeRestMapper,
) : PracticeApi {
    override fun getPracticeSummary(timeZone: String): ResponseEntity<PracticeSummaryDTO> {
        val query = GetPracticeSummaryQuery(zone = regionZone(timeZone))
        return ResponseEntity.ok(this.mapper.toDto(this.getPracticeSummaryUseCase.execute(query)))
    }
}
