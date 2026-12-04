package com.proactivedevs.lessoner.application.ports.input.commands.renametag

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagName
import com.proactivedevs.lessoner.domain.tag.TagUsage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class RenameTagHandler(
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
) : RenameTagUseCase {
    @Transactional
    override fun execute(command: RenameTagCommand): TagUsage {
        val ownerId = this.currentOwner.get()
        val name = TagName.of(command.name)
        val tag =
            this.tagRepository.findById(ownerId, TagId(command.tagId))?.takeUnless { it.isDeleted }
                ?: throw FunctionalException(ErrorCode.TAG_NOT_FOUND)
        this.tagRepository
            .findByName(ownerId, name)
            ?.takeIf { it.id != tag.id }
            ?.let { throw it.nameConflict() }
        val renamed = tag.rename(name)
        this.tagRepository.save(renamed)
        return TagUsage(renamed, this.tagRepository.countEntries(ownerId, renamed.id))
    }
}
