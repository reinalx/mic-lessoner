package com.proactivedevs.lessoner.domain.entry.search

import kotlin.math.abs
import kotlin.math.min

object TypoTolerance {
    private const val ONE_ERROR_FROM = 5
    private const val TWO_ERRORS_FROM = 8

    fun maxErrors(token: String): Int =
        when {
            token.length >= TWO_ERRORS_FROM -> 2
            token.length >= ONE_ERROR_FROM -> 1
            else -> 0
        }

    fun osaWithin(
        a: String,
        b: String,
        maxErrors: Int,
    ): Boolean = abs(a.length - b.length) <= maxErrors && osa(a, b) <= maxErrors

    private fun osa(
        a: String,
        b: String,
    ): Int {
        val distances =
            Array(a.length + 1) { i ->
                IntArray(b.length + 1) { j ->
                    if (i ==
                        0
                    ) {
                        j
                    } else if (j == 0) {
                        i
                    } else {
                        0
                    }
                }
            }
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var distance =
                    min(min(distances[i - 1][j] + 1, distances[i][j - 1] + 1), distances[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    distance = min(distance, distances[i - 2][j - 2] + 1)
                }
                distances[i][j] = distance
            }
        }
        return distances[a.length][b.length]
    }
}
