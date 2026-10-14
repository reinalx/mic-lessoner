package com.proactivedevs.lessoner.application.readmodels.classsession

import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSessionOverview
import java.time.YearMonth

data class ClassSessionList(
    val page: SearchResult<ClassSessionOverview>,
    val months: List<ClassSessionMonthCount>,
)

data class ClassSessionMonthCount(
    val month: YearMonth,
    val classCount: Long,
)
