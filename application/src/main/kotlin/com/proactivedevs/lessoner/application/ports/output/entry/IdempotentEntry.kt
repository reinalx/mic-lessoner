package com.proactivedevs.lessoner.application.ports.output.entry

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint

data class IdempotentEntry(
    val entry: Entry,
    val fingerprint: RequestFingerprint,
)
