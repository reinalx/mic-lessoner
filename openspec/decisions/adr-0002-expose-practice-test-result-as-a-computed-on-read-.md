# ADR-0002: Expose practice test result as a computed-on-read subresource at GET /practice/tests/{id}/result

## Status

accepted (auto-accepted, unreviewed)

**Domains**: practice-api, practice-domain

## Context

GET /practice/tests/{id} is loaded on every question navigation, so the full correction payload (up to 20 corrections) is separated into GET /practice/tests/{id}/result. Totals, score, mastered, and restarted counts are derived in the domain layer from the answers already persisted by the review, requiring no new tables or migrations. A review that has not been completed answers 404 PRACTICE_RESULT_NOT_FOUND; entryId is returned as null when the referenced entry no longer exists.

## Decision

The system SHALL expose practice test results as a dedicated subresource computed on read from persisted answers, returning 404 PRACTICE_RESULT_NOT_FOUND when no completed review exists.

## Consequences

Any future review-history feature must either recompute totals at query time or introduce a denormalized store; the result is treated as immutable once computed. Callers must handle 404 on this subresource independently from the parent test 404.

> Recorded by openlore decisions on 2026-12-22
> Decision ID: 1156236d


