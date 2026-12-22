package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.practice.MemoryState
import com.proactivedevs.lessoner.domain.practice.PracticeTestId
import com.proactivedevs.lessoner.domain.practice.PracticeTestProgress
import com.proactivedevs.lessoner.domain.practice.ReviewItem
import com.proactivedevs.lessoner.domain.practice.ReviewLevel
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.PracticeTestDb
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ReviewItemDb
import org.mapstruct.Mapper
import org.mapstruct.Mapping
import java.util.UUID

@Mapper(componentModel = "spring", uses = [ValueObjectMapper::class])
abstract class PracticeMapper {
    @Mapping(source = "id", target = "id")
    abstract fun toProgress(db: PracticeTestDb): PracticeTestProgress

    @Mapping(source = "entryId", target = "entryId")
    @Mapping(source = "ownerId", target = "ownerId")
    @Mapping(source = "db", target = "memory")
    abstract fun toReviewItem(db: ReviewItemDb): ReviewItem

    fun toMemoryState(db: ReviewItemDb): MemoryState =
        MemoryState(ReviewLevel(db.level.toInt()), db.mastered, db.reviewedAt, db.dueAt)

    fun toPracticeTestId(value: UUID): PracticeTestId = PracticeTestId(value)

    fun toInt(value: Short): Int = value.toInt()
}
