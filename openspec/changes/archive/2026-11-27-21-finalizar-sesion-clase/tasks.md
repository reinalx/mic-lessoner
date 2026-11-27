## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#7)

- [x] 1.1 Añadir `ClassSessionSummary` y `TagCount` a `v1/components/class-sessions/components.yml`, y
  `v1/services/class-sessions/class-sessions-finish.yml` (`post`, `finishClassSession`, sin cuerpo,
  `security: [sessionCookie, csrfHeader]`) y `class-sessions-summary.yml` (`get`, `getClassSessionSummary`), con las
  respuestas de design.md §1. Registrar los paths y los esquemas en `openapi-rest.yml`. Verificar que
  `./mvnw -pl api-rest -am generate-sources` genera `ClassSessionsApi.finishClassSession`,
  `ClassSessionsApi.getClassSessionSummary`, `ClassSessionSummaryDTO` y `TagCountDTO`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [x] 2.1 `CLASS_SESSION_ALREADY_FINISHED(409)` en `ErrorCode`, y `ClassSession.finish` lanzando ese error funcional en
  vez de `check(isActive)` (design.md §3). Verificar con `ErrorCodeTest` y tests de `ClassSession`: fija la hora de fin
  de una clase en curso; con una ya finalizada lanza `CLASS_SESSION_ALREADY_FINISHED` y no cambia nada; los tests de
  `StartClassSessionHandler` con `finishActive` siguen en verde.
- [x] 2.2 `ClassSession.durationMinutes()`. Verificar con tests: `null` en curso; 18:00 → 19:05 da `65`; 18:00:40 →
  19:05:10 da `65`; inicio y fin en el mismo minuto dan `0`.
- [x] 2.3 `ClassSessionSummary.of(session, entries, tags)` (design.md §3). Verificar con tests: contadores de
  `EntryCounts`; `pendingCount` con entradas sin explicación, sin etiquetas y completas; `topTags` con 2-1-1-1 (empate
  alfabético con tildes), con una sola etiqueta y sin etiquetas; como mucho 3; clase sin entradas con todo a `0`.

## 3. Casos de uso (`application`)

- [x] 3.1 `FinishClassSessionCommand`, `FinishClassSessionUseCase` y `FinishClassSessionHandler` (design.md §4).
  Verificar con tests MockK + Instancio: `lockOwner` antes de `findById` y antes de pedir la hora (`verifyOrder`); guarda
  la clase con la hora del `Clock` y la devuelve; `findById` sin resultado → `RESOURCE_NOT_FOUND` sin guardar; clase
  finalizada → `CLASS_SESSION_ALREADY_FINISHED` sin guardar.
- [x] 3.2 `GetClassSessionSummaryQuery`, `GetClassSessionSummaryUseCase` y `GetClassSessionSummaryHandler` (design.md
  §4). Verificar con tests: clase del propietario → resumen con sus entradas y una sola llamada a `findAllByIds` con la
  unión de etiquetas; sin etiquetas no la llama; `findById` sin resultado → `RESOURCE_NOT_FOUND` sin leer entradas.
  Verificar que `application` compila sin dependencias web.

## 4. API REST (`api-rest`)

- [x] 4.1 `ClassSessionsController.finishClassSession` y `getClassSessionSummary` con `ClassSessionRestMapper`
  (design.md §5). Verificar con tests de controlador: `200` con la clase y `endedAt`; `409` con `code`
  `CLASS_SESSION_ALREADY_FINISHED`; `404` `RESOURCE_NOT_FOUND`; `400` con `id` `abc` en las dos; `200` del resumen con
  todos los campos, `durationMinutes` `null` y `topTags` con `tag.color` como clave.

## 5. Integración (`boot`)

- [x] 5.1 `ClassSessionFinishIT` (`@IntegrationTest`, vacía `entry` y `class_session` antes de cada test) con los
  escenarios de finalizar de `specs/class-sessions/spec.md`: finalizar la clase en curso y `GET /active` en `204`;
  clase que lleva horas abierta; sin entradas; empezar otra después; ya finalizada (`409` sin cambiar `endedAt`); dos
  `POST` a la vez (`200` y `409`); otro propietario (insertada por SQL) sigue en curso; `400`, `401` y `403` sin CSRF.
- [x] 5.2 Test de concurrencia: finalizar y registrar una entrada a la vez. Verificar que la entrada queda en la clase
  con `occurredAt` no posterior a `endedAt`, o con `classSessionId` `null`.
- [x] 5.3 `ClassSessionSummaryIT` con los escenarios de resumen: flujo completo (empezar, registrar 6 entradas con
  `POST /api/entries`, 2 sin explicación o sin etiquetas, finalizar y pedir el resumen); empate de etiquetas; menos de
  tres y ninguna; completar una pendiente con `PATCH /api/entries/{id}` y ver `pendingCount` bajar; clase en curso con
  `durationMinutes` `null`; clase sin entradas; `404` de otro propietario e inexistente; `400` y `401`.

## 6. Cierre

- [x] 6.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#21 actualizado, incluido «Los datos se filtran siempre por el propietario autenticado».
  «Adaptador en `infrastructure`» y «Migraciones Flyway» no aplican: se reutilizan los puertos de #15, #18 y #47 y el
  esquema no cambia.
