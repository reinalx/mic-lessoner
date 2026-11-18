package com.proactivedevs.lessoner.domain.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.exceptions.ErrorCode
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import com.proactivedevs.lessoner.domain.owner.OwnerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.util.UUID

class ClassSessionRequestTest {
    private val active =
        ClassSession(
            ClassSessionId.new(),
            OwnerId(UUID.randomUUID()),
            null,
            null,
            Instant.parse("2026-10-14T10:00:00Z"),
        )

    @Test
    fun givenNoActiveSession_whenEnsureAllowedWith_thenEveryRequestIsAllowed() {
        ClassSessionRequest.Unspecified.ensureAllowedWith(null)
        ClassSessionRequest.NoClass.ensureAllowedWith(null)
        ClassSessionRequest.Of(ClassSessionId.new()).ensureAllowedWith(null)
    }

    @Test
    fun givenActiveSession_whenEnsureAllowedWithUnspecifiedOrTheSameClass_thenAllowed() {
        ClassSessionRequest.Unspecified.ensureAllowedWith(active)
        ClassSessionRequest.Of(active.id).ensureAllowedWith(active)
    }

    @Test
    fun givenActiveSession_whenEnsureAllowedWithNoClassOrAnotherClass_thenFailsWithTheActiveSession() {
        listOf(ClassSessionRequest.NoClass, ClassSessionRequest.Of(ClassSessionId.new())).forEach { request ->
            val failure = assertThrows<FunctionalException> { request.ensureAllowedWith(active) }

            assertThat(failure.code).isEqualTo(ErrorCode.CLASS_SESSION_ALREADY_ACTIVE.code)
            assertThat(failure.details).isEqualTo(active.alreadyActiveError().details)
        }
    }

    @Test
    fun givenEachRequest_whenFingerprintPart_thenOnlyUnspecifiedHasNone() {
        val id = ClassSessionId.new()

        assertThat(ClassSessionRequest.Unspecified.fingerprintPart()).isNull()
        assertThat(ClassSessionRequest.NoClass.fingerprintPart()).isEqualTo("classSession:none")
        assertThat(ClassSessionRequest.Of(id).fingerprintPart()).isEqualTo("classSession:${id.value}")
    }

    @Test
    fun givenEachRequest_whenToChange_thenUnspecifiedKeepsAndTheRestMove() {
        val id = ClassSessionId.new()

        assertThat(ClassSessionRequest.Unspecified.toChange()).isEqualTo(ClassSessionChange.Keep)
        assertThat(ClassSessionRequest.NoClass.toChange()).isEqualTo(ClassSessionChange.MoveTo(null))
        assertThat(ClassSessionRequest.Of(id).toChange()).isEqualTo(ClassSessionChange.MoveTo(id))
    }
}
