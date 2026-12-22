package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.apigenerator.openapi.api.PracticeApi
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerRequestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeAnswerResultDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeTestResultDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.StartPracticeTestRequestDTO
import com.proactivedevs.lessoner.apirest.parameters.regionZone
import com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest.AbandonPracticeTestCommand
import com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest.AbandonPracticeTestUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.answerpracticequestion.AnswerPracticeQuestionUseCase
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartPracticeTestCommand
import com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest.StartPracticeTestUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary.GetPracticeSummaryUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest.GetPracticeTestQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetest.GetPracticeTestUseCase
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult.GetPracticeTestResultQuery
import com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult.GetPracticeTestResultUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class PracticeController(
    private val getPracticeSummaryUseCase: GetPracticeSummaryUseCase,
    private val startPracticeTestUseCase: StartPracticeTestUseCase,
    private val getPracticeTestUseCase: GetPracticeTestUseCase,
    private val answerPracticeQuestionUseCase: AnswerPracticeQuestionUseCase,
    private val abandonPracticeTestUseCase: AbandonPracticeTestUseCase,
    private val getPracticeTestResultUseCase: GetPracticeTestResultUseCase,
    private val mapper: PracticeRestMapper,
) : PracticeApi {
    override fun getPracticeSummary(timeZone: String): ResponseEntity<PracticeSummaryDTO> {
        val query = GetPracticeSummaryQuery(zone = regionZone(timeZone))
        return ResponseEntity.ok(this.mapper.toDto(this.getPracticeSummaryUseCase.execute(query)))
    }

    override fun startPracticeTest(
        startPracticeTestRequestDTO: StartPracticeTestRequestDTO,
    ): ResponseEntity<PracticeTestDTO> {
        val command = StartPracticeTestCommand(zone = regionZone(startPracticeTestRequestDTO.timeZone))
        val started = this.startPracticeTestUseCase.execute(command)
        val status = if (started.created) HttpStatus.CREATED else HttpStatus.OK
        return ResponseEntity.status(status).body(this.mapper.toDto(started.test))
    }

    override fun getPracticeTest(id: UUID): ResponseEntity<PracticeTestDTO> =
        ResponseEntity.ok(this.mapper.toDto(this.getPracticeTestUseCase.execute(GetPracticeTestQuery(id))))

    override fun getPracticeTestResult(id: UUID): ResponseEntity<PracticeTestResultDTO> {
        val detail = this.getPracticeTestResultUseCase.execute(GetPracticeTestResultQuery(id))
        return ResponseEntity.ok(this.mapper.toDto(detail))
    }

    override fun answerPracticeQuestion(
        id: UUID,
        questionId: UUID,
        practiceAnswerRequestDTO: PracticeAnswerRequestDTO,
    ): ResponseEntity<PracticeAnswerResultDTO> {
        val command = this.mapper.toCommand(id, questionId, practiceAnswerRequestDTO)
        return ResponseEntity.ok(this.mapper.toDto(this.answerPracticeQuestionUseCase.execute(command)))
    }

    override fun abandonPracticeTest(id: UUID): ResponseEntity<PracticeTestDTO> {
        val test = this.abandonPracticeTestUseCase.execute(AbandonPracticeTestCommand(id))
        return ResponseEntity.ok(this.mapper.toDto(test))
    }
}
