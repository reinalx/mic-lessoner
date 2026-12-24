package com.proactivedevs.lessoner.domain.exceptions

enum class ErrorCode(
    val status: Int,
    val message: String,
) {
    RESOURCE_NOT_FOUND(404, "Resource not found"),
    ENTRY_NOT_FOUND(404, "Entry not found"),
    TAG_NOT_FOUND(404, "Tag not found"),
    USER_NOT_FOUND(404, "User not found"),
    USERNAME_IN_USE(409, "The username is already in use"),
    INVALID_NEW_PASSWORD(400, "The password does not meet the length rules"),
    CLASS_SESSION_NOT_FOUND(404, "Class session not found"),
    INVALID_CREDENTIALS(401, "Invalid credentials"),
    LOGIN_LOCKED(429, "Too many failed login attempts"),
    UNAUTHENTICATED(401, "Authentication is required"),
    SESSION_EXPIRED(401, "The session has expired"),
    ACCESS_DENIED(403, "Access denied"),
    IDEMPOTENCY_KEY_REUSED(409, "The idempotency key was already used with other content"),
    CLASS_SESSION_ALREADY_ACTIVE(409, "There is already a class session in progress"),
    CLASS_SESSION_ALREADY_FINISHED(409, "The class session is already finished"),
    TAG_NAME_IN_USE(409, "There is already a tag with that name"),
    TAG_NAME_DELETED(409, "A deleted tag has that name"),
    PRACTICE_TEST_NOT_FOUND(404, "Practice test not found"),
    PRACTICE_RESULT_NOT_FOUND(404, "The practice test has no result"),
    PRACTICE_QUESTION_NOT_FOUND(404, "Practice question not found"),
    NOTHING_TO_PRACTICE(409, "There is nothing to review"),
    PRACTICE_TEST_FINISHED(409, "The practice test is already finished"),
    PRACTICE_QUESTION_UNAVAILABLE(409, "The question cannot be answered now"),
    INVALID_PRACTICE_ANSWER(400, "The answer does not fit the question"),
    ;

    val code: String get() = name
}
