package com.proactivedevs.lessoner.apirest.practice

import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryInProgressTestDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.PracticeSummaryNextReviewDTO
import com.proactivedevs.lessoner.domain.practice.NextReview
import com.proactivedevs.lessoner.domain.practice.PracticeSummary
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class PracticeRestMapper {
    @Mapping(source = "counts.total", target = "totalEntries")
    @Mapping(source = "counts.due", target = "dueEntries")
    @Mapping(source = "counts.new", target = "newEntries")
    @Mapping(source = "counts.recall", target = "recallEntries")
    @Mapping(source = "counts.mastered", target = "masteredEntries")
    abstract fun toDto(summary: PracticeSummary): PracticeSummaryDTO

    @Mapping(source = "entries", target = "propertyEntries")
    abstract fun toDto(nextReview: NextReview): PracticeSummaryNextReviewDTO

    abstract fun toDto(progress: PracticeTestProgress): PracticeSummaryInProgressTestDTO

    fun toValue(id: PracticeTestId): UUID = id.value
}
