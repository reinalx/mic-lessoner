package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.apigenerator.openapi.api.PracticeApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerResultDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.StartPracticeTestRequestDTO
import com.proactivedevs.lessoner.apirest.parameters.regionZone
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class PracticeController(
    private val getPracticeSummaryUseCase: GetPracticeSummaryUseCase,
    private val mapper: PracticeRestMapper,
) : PracticeApi {
    override fun getPracticeSummary(timeZone: String): ResponseEntity<PracticeSummaryDTO> {
        val query = GetPracticeSummaryQuery(zone = regionZone(timeZone))
        return ResponseEntity.ok(this.mapper.toDto(this.getPracticeSummaryUseCase.execute(query)))
    }

    override fun startPracticeTest(
        startPracticeTestRequestDTO: StartPracticeTestRequestDTO,
    ): ResponseEntity<PracticeTestDTO> = notImplemented()

    override fun getPracticeTest(id: UUID): ResponseEntity<PracticeTestDTO> = notImplemented()

    override fun answerPracticeQuestion(
        id: UUID,
        questionId: UUID,
        practiceAnswerRequestDTO: PracticeAnswerRequestDTO,
    ): ResponseEntity<PracticeAnswerResultDTO> = notImplemented()

    override fun abandonPracticeTest(id: UUID): ResponseEntity<PracticeTestDTO> = notImplemented()

    // The contract is published ahead of its use cases so the SPA can work against it
    private fun <T> notImplemented(): ResponseEntity<T> = ResponseEntity(HttpStatus.NOT_IMPLEMENTED)
}
