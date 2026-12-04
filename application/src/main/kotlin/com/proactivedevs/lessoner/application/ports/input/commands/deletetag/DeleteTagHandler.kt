package com.proactivedevs.lessoner.application.ports.input.commands.deletetag

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.tag.TagId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class DeleteTagHandler(
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
    private val clock: Clock,
) : DeleteTagUseCase {
    @Transactional
    override fun execute(command: DeleteTagCommand) {
        val tag =
            this.tagRepository.findById(this.currentOwner.get(), TagId(command.tagId))
                ?: throw FunctionalException(ErrorCode.TAG_NOT_FOUND)
        if (!tag.isDeleted) this.tagRepository.save(tag.delete(this.clock.instant()))
    }
}
