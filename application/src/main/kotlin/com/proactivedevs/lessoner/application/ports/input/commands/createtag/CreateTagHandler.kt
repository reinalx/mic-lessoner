package com.proactivedevs.lessoner.application.ports.input.commands.createtag

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class CreateTagHandler(
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : CreateTagUseCase {
    @Transactional
    override fun execute(command: CreateTagCommand): TagCreation {
        val ownerId = this.currentOwner.get()
        val name = TagName.of(command.name)
        val existing = this.tagRepository.findByName(ownerId, name)
        if (existing == null) {
            val created = Tag.create(ownerId, name, this.clock.instant())
            this.tagRepository.save(created)
            return TagCreation(TagUsage(created, 0), recovered = false)
        }
        if (!existing.isDeleted) throw existing.nameConflict()
        val recovered = existing.recover()
        this.tagRepository.save(recovered)
        val entries = this.tagRepository.countEntries(ownerId, recovered.id)
        return TagCreation(TagUsage(recovered, entries), recovered = true)
    }
}
