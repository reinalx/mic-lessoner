package com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries

import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.domain.owner.OwnerId
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.instancio.Instancio
import org.junit.jupiter.api.Test

class CountPendingEntriesHandlerTest {
    private val entryRepository = mockk<EntryRepository>()
    private val currentOwner = mockk<CurrentOwner>()
    private val handler = CountPendingEntriesHandler(this.entryRepository, this.currentOwner)

    @Test
    fun givenPendingEntries_whenExecute_thenCountsThePendingOnesOfTheCurrentOwner() {
        // Given
        val owner = Instancio.create(OwnerId::class.java)
        every { currentOwner.get() } returns owner
        every { entryRepository.count(owner, EntryFilters(pending = true)) } returns 7

        // When
        val count = this.handler.execute(CountPendingEntriesQuery)

        // Then
        assertThat(count).isEqualTo(7)
    }
}
