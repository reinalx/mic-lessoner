package com.proactivedevs.lessoner.application.ports.input.queries.listpracticetests

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeMonthCount
import com.proactivedevs.lessoner.application.readmodels.practice.PracticeTestList
import com.proactivedevs.lessoner.domain.classsession.MonthRange
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.YearMonth

@Service
class ListPracticeTestsHandler(
    private val practiceRepository: PracticeRepository,
    private val currentOwner: CurrentOwner,
) : ListPracticeTestsUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListPracticeTestsQuery): PracticeTestList {
        val ownerId = this.currentOwner.get()
        val page = this.practiceRepository.findPastTests(ownerId, query.page, query.size)
        val months =
            page.items
                .map { YearMonth.from(it.finishedAt.atZone(query.zone)) }
                .distinct()
                .map { month ->
                    val range = MonthRange.of(month, query.zone)
                    PracticeMonthCount(
                        month,
                        this.practiceRepository.countPastTestsEndedBetween(ownerId, range.from, range.to),
                    )
                }
        return PracticeTestList(
            page,
            months,
            this.practiceRepository
                .countPastTests(ownerId)
                .abandoned
                .toLong(),
        )
    }
}
