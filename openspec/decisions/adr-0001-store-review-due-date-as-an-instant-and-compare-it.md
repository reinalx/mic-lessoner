# ADR-0001: Store review due date as an instant and compare it with the start of tomorrow in the client timezone

## Status

accepted (auto-accepted, unreviewed)

**Domains**: practice

## Context

due_at = reviewed_at + N x 24h is stored as an instant; an entry is due when due_at is before the start of tomorrow in the requested timeZone. Overdue entries keep counting and no zone needs to be stored. Approved in openspec change 148-resumen-repaso.

## Decision

The system SHALL store review due dates as timezone-agnostic instants and determine whether an entry is due by comparing its due_at value against the start of tomorrow in the client-supplied timezone.

## Consequences

Daylight-saving shifts can move a due date by one hour; the practice module is separate from entry so Leitner can later be replaced inside MemoryState.

> Recorded by openlore decisions on 2026-12-21
> Decision ID: 7e6cb7f7


