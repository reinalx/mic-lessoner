package com.proactivedevs.lessoner.application.readmodels.practice

import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.practice.PracticeTestOverview
import java.time.YearMonth

data class PracticeMonthCount(
    val month: YearMonth,
    val testCount: Long,
)

data class PracticeTestList(
    val page: SearchResult<PracticeTestOverview>,
    val months: List<PracticeMonthCount>,
    val abandonedTests: Long,
)
