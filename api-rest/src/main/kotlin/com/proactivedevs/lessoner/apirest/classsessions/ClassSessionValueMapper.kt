package com.proactivedevs.lessoner.apirest.classsessions

import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

@Component
class ClassSessionValueMapper {
    fun toValue(id: ClassSessionId): UUID = id.value

    fun toValue(title: ClassSessionTitle?): String? = title?.value

    fun toValue(note: ClassSessionNote?): String? = note?.value

    fun toOffsetDateTime(instant: Instant?): OffsetDateTime? = instant?.atOffset(ZoneOffset.UTC)

    fun toValue(month: YearMonth): String = month.toString()

    fun toFinishActive(value: Boolean?): Boolean = value == true
}
