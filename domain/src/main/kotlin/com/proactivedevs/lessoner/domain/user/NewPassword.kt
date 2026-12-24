package com.proactivedevs.lessoner.domain.user

import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException

data class NewPassword private constructor(
    val value: String,
) {
    override fun toString(): String = "NewPassword"

    companion object {
        const val MIN_LENGTH = 8

        // bcrypt ignores everything beyond this.
        const val MAX_BYTES = 72

        fun of(raw: String): NewPassword {
            val isLongEnough = raw.codePointCount(0, raw.length) >= MIN_LENGTH
            if (!isLongEnough || raw.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
                throw FunctionalException(ErrorCode.INVALID_NEW_PASSWORD)
            }
            return NewPassword(raw)
        }
    }
}
