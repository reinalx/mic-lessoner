## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#96)

- [ ] 1.1 Rama `feat/148-resumen-repaso` desde `main` actualizada.
- [ ] 1.2 `v1/components/practice/components.yml` con `PracticeSummary`, `NextReview` y `PracticeTestProgress`
  (design.md §2): todos los campos `required`, descripciones en inglés de qué cuenta cada uno, `minimum: 0` en los
  contadores (`1` en `NextReview.entries` y `PracticeTestProgress.questions`), `format: date` y `format: uuid`, y los
  anulables con `allOf` + `nullable: true`.
- [ ] 1.3 `v1/services/practice/practice-summary.yml` con `GET` (`tags: [practice]`, `operationId:
  getPracticeSummary`), el parámetro `timeZone` obligatorio como en `metrics-summary.yml` (`maxLength: 64`, ejemplo
  `Europe/Madrid`) y las respuestas `200`, `400`, `401` y `500`. Registrar en `openapi-rest.yml` el tag `practice`
  («Review your entries with tests»), el path `/practice/summary` y los esquemas.
- [ ] 1.4 Verificar que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` genera `PracticeApi.getPracticeSummary`, `PracticeSummaryDTO`,
  `NextReviewDTO` y `PracticeTestProgressDTO`.

## 2. Dominio (`domain/practice`)

- [ ] 2.1 `ReviewLevel` con sus plazos y su `DomainGenerator` (design.md §3). Verificar con tests: niveles 1–5 dan 1,
  3, 7, 14 y 30 días; 0 y 6 se rechazan.
- [ ] 2.2 `MemoryState.reviewed(...)`, `isDue(endOfToday)` y `ReviewItem`. Verificar con tests: nivel 2 repasado el 10
  de diciembre a las 18:00 vence el 13 a las 18:00; dominada vence a los 60 días; `isDue` es `true` justo antes del
  inicio de mañana y `false` en ese instante; una atrasada sigue vencida.
- [ ] 2.3 `PracticeTestId`, `PracticeTestProgress` (rechaza `answered` mayor que `questions`), `ReviewCounts`
  (`due`, `isUpToDate`) y `NextReview`. Verificar con tests.
- [ ] 2.4 `PracticeSummary.of(...)` y `PracticeSummary.practiceSince(...)` (design.md §3). Verificar con tests los
  escenarios de «Toca repasar» y «Siguiente repaso» de la spec: 2 clases con algo para repasar → `true`; 1 clase,
  nada para repasar o clase en curso → `false`; `nextReview` solo al día; sin entradas, todo a 0 y `null`;
  `practiceSince` usa la última respuesta y, sin ella, la primera entrada.

## 3. Caso de uso (`application`)

- [ ] 3.1 Puerto `ports/output/practice/PracticeRepository` (design.md §6) y
  `ClassSessionRepository.countFinishedEndedAfter(ownerId, since)`.
- [ ] 3.2 `GetPracticeSummaryQuery`, `GetPracticeSummaryUseCase` y `GetPracticeSummaryHandler` (design.md §7).
  Verificar con tests MockK + Instancio: usa el propietario de `CurrentOwner`; calcula `endOfToday` con el `Clock` y la
  zona de la query (23:30 UTC del 11 de diciembre con `Europe/Madrid` → inicio del 13 de diciembre en Madrid); solo pide
  `nextReview` si está al día; sin última respuesta cuenta las clases desde la primera entrada; sin entradas ni
  respuestas no pide `countFinishedEndedAfter`; con una clase en curso, `reminder` es `false`.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 Migraciones `create_review_item` y `create_practice_test` (design.md §5), entidades `ReviewItemDb` y
  `PracticeTestDb` y sus mappers MapStruct. Verificar que Flyway migra y Hibernate valida al arrancar los IT.
- [ ] 4.2 `PracticePostgresqlAdapter` con las consultas de design.md §6. Verificar en
  `boot/.../persistence/PracticeRepositoryIT`: cuenta nuevas, para recordar (antes de `endOfToday`, atrasadas incluidas)
  y dominadas; excluye eliminadas y vuelve a contar al restaurar; al purgar una eliminada se borra su `review_item`;
  `nextReview` da el primer día y cuántas vencen ese día en la zona pedida (bordes de medianoche en `Europe/Madrid`);
  repaso a medias solo con `ended_at` nulo; `lastAnsweredAt` toma el máximo de terminados, abandonados y a medias;
  `firstEntryAt` ignora eliminadas; siempre filtrado por propietario.
- [ ] 4.3 `ClassSessionPostgresqlAdapter.countFinishedEndedAfter`. Verificar en `ClassSessionRepositoryIT`: cuenta las
  terminadas después del instante (no las de antes ni la que está en curso) y solo del propietario.

## 5. API REST (`api-rest`)

- [ ] 5.1 `PracticeController` y `PracticeRestMapper` (design.md §8). Verificar con `PracticeControllerTest`: `200` con
  el JSON completo (`nextReview` con `date` `yyyy-MM-dd`, `inProgressTest` con `id`, `answered` y `questions`, y ambos
  `null` cuando corresponde); `400 VALIDATION_ERROR` con el campo `timeZone` si falta, no existe o es un desfase, sin
  llamar al caso de uso.

## 6. Integración (`boot`)

- [ ] 6.1 `boot/.../practice/PracticeSummaryIT` (`@IntegrationTest`) con los escenarios de la spec de `practice`,
  insertando estados de repaso y repasos con fechas relativas a ahora: cifras con nuevas, para recordar, atrasadas y
  dominadas (59 y 60 días); errores, mejoras y pendientes; eliminada y restaurada; recién registrada; «toca repasar»
  con 2 clases, con 1, sin nada para repasar, con clase en curso y sin haber repasado nunca; repaso a medias; siguiente
  repaso; día distinto según `timeZone`; `400` sin zona o con zona no válida; `401` sin sesión; otro propietario fuera.

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (Spotless/ktlint y cobertura JaCoCo incluidos) y checklist de la definición de hecho
  de #148 marcado.
