package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryText
import com.proactivedevs.lessoner.domain.entry.Explanation
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class RegisterEntryHandler(
    private val entryRepository: EntryRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : RegisterEntryUseCase {
    @Transactional
    override fun execute(command: RegisterEntryCommand): RegisteredEntry {
        val ownerId = this.currentOwner.get()
        val entry =
            Entry.register(
                ownerId,
                EntryText.of(command.originalText),
                EntryText.of(command.correctedText),
                Explanation.ofNullable(command.explanation),
                this.clock.instant(),
            )
        val fingerprint = entry.registrationFingerprint()
        if (this.entryRepository.insertIfAbsent(entry, command.idempotencyKey, fingerprint)) {
            return RegisteredEntry(entry, replayed = false)
        }

        val existing =
            checkNotNull(this.entryRepository.findByIdempotencyKey(ownerId, command.idempotencyKey)) {
                "The idempotency key conflicted but its entry was not found"
            }
        if (existing.fingerprint != fingerprint) throw FunctionalException(ErrorCode.IDEMPOTENCY_KEY_REUSED)
        return RegisteredEntry(existing.entry, replayed = true)
    }
}
