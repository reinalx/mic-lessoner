package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PracticeTestDb
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.util.UUID

@Mapper(componentModel = "spring")
abstract class PracticeMapper {
    @Mapping(source = "id", target = "id")
    abstract fun toProgress(db: PracticeTestDb): PracticeTestProgress

    fun toPracticeTestId(value: UUID): PracticeTestId = PracticeTestId(value)

    fun toInt(value: Short): Int = value.toInt()
}
