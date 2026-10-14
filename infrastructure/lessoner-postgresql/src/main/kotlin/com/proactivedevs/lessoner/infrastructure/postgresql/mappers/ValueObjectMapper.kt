package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class ValueObjectMapper {
    fun toUsername(value: String): Username = Username.of(value)

    fun toValue(username: Username): String = username.value

    fun toOwnerId(value: UUID): OwnerId = OwnerId(value)

    fun toValue(ownerId: OwnerId): UUID = ownerId.value

    fun toPasswordFingerprint(value: String): PasswordFingerprint = PasswordFingerprint.restore(value)

    fun toValue(fingerprint: PasswordFingerprint): String = fingerprint.value

    fun toClassSessionId(value: UUID): ClassSessionId = ClassSessionId(value)

    fun toValue(id: ClassSessionId): UUID = id.value

    fun toClassSessionTitle(value: String?): ClassSessionTitle? = ClassSessionTitle.ofOrNull(value)

    fun toValue(title: ClassSessionTitle?): String? = title?.value

    fun toClassSessionNote(value: String?): ClassSessionNote? = ClassSessionNote.ofOrNull(value)

    fun toValue(note: ClassSessionNote?): String? = note?.value
}
