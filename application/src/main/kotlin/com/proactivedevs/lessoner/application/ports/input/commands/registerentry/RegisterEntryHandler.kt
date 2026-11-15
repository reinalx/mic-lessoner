package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.tag.TagId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class RegisterEntryHandler(
    private val entryRepository: EntryRepository,
    private val classSessionRepository: ClassSessionRepository,
    private val currentOwner: CurrentOwner,
    private val taggedEntries: TaggedEntries,
    private val clock: Clock,
) : RegisterEntryUseCase {
    @Transactional
    override fun execute(command: RegisterEntryCommand): RegisteredEntry {
        val ownerId = this.currentOwner.get()
        val tagIds = command.tagIds.mapTo(mutableSetOf(), ::TagId)
        val tags = this.taggedEntries.tagsOf(ownerId, tagIds)
        this.classSessionRepository.lockOwner(ownerId)
        val activeSession = this.classSessionRepository.findActive(ownerId)
        val entry =
            Entry.register(
                ownerId,
                EntryText.of(command.originalText),
                EntryText.of(command.correctedText),
                Explanation.ofNullable(command.explanation),
                tagIds,
                activeSession,
                this.clock.instant(),
            )
        val fingerprint = entry.registrationFingerprint()
        if (this.entryRepository.insertIfAbsent(entry, command.idempotencyKey, fingerprint)) {
            return RegisteredEntry(TaggedEntry(entry, tags), replayed = false)
        }

        val existing =
            checkNotNull(this.entryRepository.findByIdempotencyKey(ownerId, command.idempotencyKey)) {
                "The idempotency key conflicted but its entry was not found"
            }
        if (existing.fingerprint != fingerprint) throw FunctionalException(ErrorCode.IDEMPOTENCY_KEY_REUSED)
        return RegisteredEntry(this.taggedEntries.of(ownerId, existing.entry), replayed = true)
    }
}
