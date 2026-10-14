package com.proactivedevs.lessoner.infrastructure.postgresql.mappers

import com.proactivedevs.lessoner.domain.auth.PasswordFingerprint
import com.proactivedevs.lessoner.domain.auth.Username
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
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

    fun toEntryId(value: UUID): EntryId = EntryId(value)

    fun toValue(entryId: EntryId): UUID = entryId.value

    fun toEntryText(value: String): EntryText = EntryText.of(value)

    fun toValue(text: EntryText): String = text.value

    fun toExplanation(value: String?): Explanation? = Explanation.ofNullable(value)

    fun toValue(explanation: Explanation?): String? = explanation?.value

    fun toValue(key: IdempotencyKey): UUID = key.value

    fun toRequestFingerprint(value: String): RequestFingerprint = RequestFingerprint.restore(value)

    fun toValue(fingerprint: RequestFingerprint): String = fingerprint.value

    fun toTagId(value: UUID): TagId = TagId(value)

    fun toValue(tagId: TagId): UUID = tagId.value

    fun toTagName(value: String): TagName = TagName.of(value)

    fun toValue(name: TagName): String = name.value

    fun toClassSessionId(value: UUID): ClassSessionId = ClassSessionId(value)

    fun toValue(id: ClassSessionId): UUID = id.value

    fun toClassSessionTitle(value: String?): ClassSessionTitle? = ClassSessionTitle.ofOrNull(value)

    fun toValue(title: ClassSessionTitle?): String? = title?.value

    fun toClassSessionNote(value: String?): ClassSessionNote? = ClassSessionNote.ofOrNull(value)

    fun toValue(note: ClassSessionNote?): String? = note?.value
}
