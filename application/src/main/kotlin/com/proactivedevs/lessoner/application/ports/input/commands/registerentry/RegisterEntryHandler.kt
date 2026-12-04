package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.application.ports.output.classsession.ClassSessionRepository
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.entry.IdempotentEntry
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntry
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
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
        val originalText = EntryText.of(command.originalText)
        val correctedText = EntryText.of(command.correctedText)
        val explanation = Explanation.ofNullable(command.explanation)
        val tagIds = command.tagIds.mapTo(mutableSetOf(), ::TagId)
        val fingerprint =
            Entry.fingerprintOf(
                originalText,
                correctedText,
                explanation,
                tagIds,
                command.classSession,
                command.type,
            )

        this.entryRepository
            .findByIdempotencyKey(ownerId, command.idempotencyKey)
            ?.let { return this.replay(ownerId, it, fingerprint) }

        val tags = this.taggedEntries.assignable(ownerId, tagIds)
        this.classSessionRepository.lockOwner(ownerId)
        val active = this.classSessionRepository.findActive(ownerId)
        command.classSession.ensureAllowedWith(active)
        val entry =
            Entry.register(
                ownerId,
                originalText,
                correctedText,
                explanation,
                tagIds,
                active ?: this.chosenSession(ownerId, command.classSession),
                this.clock.instant(),
                command.classSession,
                command.type,
            )
        if (this.entryRepository.insertIfAbsent(entry, command.idempotencyKey, fingerprint)) {
            return RegisteredEntry(TaggedEntry(entry, tags), replayed = false)
        }

        val existing =
            checkNotNull(this.entryRepository.findByIdempotencyKey(ownerId, command.idempotencyKey)) {
                "The idempotency key conflicted but its entry was not found"
            }
        return this.replay(ownerId, existing, fingerprint)
    }

    private fun chosenSession(
        ownerId: OwnerId,
        requested: ClassSessionRequest,
    ): ClassSession? =
        when (requested) {
            ClassSessionRequest.Unspecified, ClassSessionRequest.NoClass -> null
            is ClassSessionRequest.Of ->
                this.classSessionRepository.findById(ownerId, requested.id)
                    ?: throw FunctionalException(ErrorCode.CLASS_SESSION_NOT_FOUND)
        }

    private fun replay(
        ownerId: OwnerId,
        existing: IdempotentEntry,
        fingerprint: RequestFingerprint,
    ): RegisteredEntry {
        if (existing.fingerprint != fingerprint) throw FunctionalException(ErrorCode.IDEMPOTENCY_KEY_REUSED)
        return RegisteredEntry(this.taggedEntries.of(ownerId, existing.entry), replayed = true)
    }
}
