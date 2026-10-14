## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#8)

- [x] 1.1 Añadir `ClassSessionPage`, `ClassSessionOverview` y `ClassSessionMonth` a
  `v1/components/class-sessions/components.yml`, y `get` (`listClassSessions`, parámetros `timeZone`, `page` y `size`)
  a `v1/services/class-sessions/class-sessions.yml`, con las respuestas `200`, `400`, `401` y `500` de design.md §1.
  Registrar los esquemas en `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `ClassSessionsApi.listClassSessions` con `@Min`/`@Max` en `page` y `size`, `ClassSessionPageDTO`,
  `ClassSessionOverviewDTO` y `ClassSessionMonthDTO`, y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml`
  no da errores.

## 2. Dominio

- [x] 2.1 `ClassSession.startMonth(zone)` y `MonthRange.of(month, zone)` (design.md §3). Verificar con tests: una clase
  del 31 oct 2026 a las 23:30 UTC es `2026-11` en `Europe/Madrid` y `2026-10` en `UTC`; el intervalo de octubre de
  2026 en Madrid va del 30 sep 22:00 UTC al 31 oct 23:00 UTC (cambio de horario incluido).
- [x] 2.2 `ClassEntryStats.of(entries)`, extraída de `ClassSessionSummary.of` (#21), y `ClassSessionOverview.of(session,
  entries)`. Verificar con tests: 6 entradas con 2 pendientes dan `6`, `6`, `0` y `2`; sin entradas, todo a `0`;
  `durationMinutes` `65` de 18:00 a 19:05; rechaza una clase en curso y entradas de otra clase; los tests de
  `ClassSessionSummary` de #21 siguen en verde.

## 3. Casos de uso (`application`)

- [x] 3.1 Puertos `ClassSessionRepository.findFinished` y `countFinishedStartedBetween`,
  `EntryRepository.findByClassSessions` y el read model `readmodels/ClassSessionList`. Verificar que `application`
  compila sin dependencias web.
- [x] 3.2 `ListClassSessionsQuery`, `ListClassSessionsUseCase` y `ListClassSessionsHandler` (design.md §4). Verificar
  con tests MockK + Instancio: los elementos salen en el orden de la página con las entradas de cada clase; una sola
  llamada a `findByClassSessions` con los ids de la página y ninguna si está vacía; un recuento por mes distinto de la
  página, con el intervalo en la zona pedida; `months` de más reciente a más antiguo; filtra por el propietario de
  `CurrentOwner`.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migración `V<AAAAMMDDHHmm>__add_finished_class_session_index.sql` (design.md §5), con marca posterior a las de
  #15, #18 y #47. Verificar con `DatabaseMigrationIT` y con Hibernate en `validate`.
- [x] 4.2 `findFinished`, `countFinishedStartedBetween` y `findByClassSessions` con QueryDSL en los adaptadores
  (design.md §5). Verificar con `ClassSessionRepositoryIT` y `EntryRepositoryIT` (Testcontainers): solo clases
  finalizadas y del propietario, por `started_at` y `id` descendentes, con `totalElements` y `totalPages`; página más
  allá de la última vacía; recuento dentro del intervalo `[desde, hasta)`; `findByClassSessions` trae las etiquetas de
  cada entrada sin consultas por entrada (contando sentencias con el `Statistics` de Hibernate) y no trae entradas de
  otro propietario.

## 5. API REST (`api-rest`)

- [x] 5.1 `ClassSessionsController.listClassSessions`, el mapeo a `ClassSessionPageDTO` e
  `InvalidRequestParameterException` en `GlobalExceptionHandler` (design.md §6). Verificar con tests de controlador:
  `200` con todos los campos y `month` como `"2026-10"`; `400 VALIDATION_ERROR` con `timeZone` en `errors` para
  `Europe/Atlantis`, `+02:00` y `Z`, y sin `timeZone`; `400` con `size=0`, `size=51`, `page=-1` y `page=abc`.

## 6. Integración (`boot`)

- [x] 6.1 `ClassSessionListIT` (`@IntegrationTest`, vacía `entry_tag`, `entry` y `class_session` antes de cada test)
  con los escenarios de `specs/class-sessions/spec.md`: orden; la clase en curso no sale; contadores de una clase con
  6 entradas (registradas con `POST /api/entries` durante la clase) y 2 pendientes; clase sin entradas; sin clases;
  45 clases en 3 páginas sin repeticiones; página más allá de la última; `months` de un mes partido entre dos páginas y
  de la clase del 31 de octubre a las 23:30 UTC en `Europe/Madrid`; clases de otro propietario (insertadas por SQL);
  `400` y `401`.
- [x] 6.2 En el mismo IT, comparar cada elemento del listado con `GET /api/class-sessions/{id}/summary` de su clase.
  Verificar que coinciden `session`, `durationMinutes` y los cuatro contadores.

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#24 actualizado, incluido «Los datos se filtran siempre por el propietario autenticado». Anotar
  en la PR que `PATCH /api/class-sessions/{id}` está en #15 y que `GET /api/class-sessions/{id}` no se añade
  (design.md §2).
