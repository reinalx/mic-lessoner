package com.proactivedevs.lessoner.application.ports.input.commands.seedtagcatalog

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.InitialTagCatalog
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class SeedInitialTagCatalogHandler(
    private val tagRepository: TagRepository,
    private val clock: Clock,
) : SeedInitialTagCatalogUseCase {
    @Transactional
    override fun execute(command: SeedInitialTagCatalogCommand) {
        val ownerId = OwnerId(command.ownerId)
        val now = this.clock.instant()
        if (this.tagRepository.claimInitialCatalog(ownerId, now)) {
            this.tagRepository.saveAll(InitialTagCatalog.tagsFor(ownerId, now))
        }
    }
}
