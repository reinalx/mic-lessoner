package com.proactivedevs.lessoner.apirest.parameters

import com.proactivedevs.lessoner.apirest.errors.InvalidRequestParameterException
import java.time.DateTimeException
import java.time.ZoneId
import java.time.ZoneOffset

const val TIME_ZONE = "timeZone"

fun regionZone(timeZone: String?): ZoneId =
    try {
        timeZone?.let(ZoneId::of)?.takeUnless { it is ZoneOffset }
    } catch (_: DateTimeException) {
        null
    } ?: throw InvalidRequestParameterException(TIME_ZONE)
