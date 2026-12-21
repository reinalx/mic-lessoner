package com.proactivedevs.lessoner.infrastructure.postgresql.entities

import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.practice.Grade
import com.proactivedevs.lessoner.domain.practice.QuestionState
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "practice_question")
class PracticeQuestionDb(
    @Id
    var id: UUID = UUID(0, 0),
    var position: Short = 1,
    var entryId: UUID? = null,
    @Enumerated(EnumType.STRING)
    var entryType: EntryType = EntryType.ERROR,
    var originalText: String = "",
    var correctedText: String = "",
    var explanation: String? = null,
    @JdbcTypeCode(SqlTypes.JSON)
    var exercise: ExerciseJson = ExerciseJson(),
    @Enumerated(EnumType.STRING)
    var state: QuestionState = QuestionState.PENDING,
    @JdbcTypeCode(SqlTypes.ARRAY)
    var writtenAttempt: Array<String>? = null,
    @JdbcTypeCode(SqlTypes.ARRAY)
    var response: Array<String>? = null,
    @Enumerated(EnumType.STRING)
    var grade: Grade? = null,
    var hintUsed: Boolean? = null,
    var elapsedMs: Int = 0,
    var answeredAt: Instant? = null,
    var levelBefore: Short? = null,
    var masteredBefore: Boolean? = null,
    var levelAfter: Short? = null,
    var masteredAfter: Boolean? = null,
)
