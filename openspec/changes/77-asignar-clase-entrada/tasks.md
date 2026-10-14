## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#24)

- [ ] 1.1 Añadir `ClassSessionAssignment` a `v1/components/entries/components.yml` y el campo opcional `classSession`
  a `RegisterEntryRequest` y `EditEntryRequest`; en `entries.yml`, el `404 NotFound` y el `409` con
  `anyOf: [Problem, ClassSessionAlreadyActiveProblem]`; en `entries-detail.yml`, el `409`
  `ClassSessionAlreadyActiveProblem` y el `code` nuevo en la descripción del `404` (design.md §1). Registrar el esquema
  en `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `ClassSessionAssignmentDTO(id: UUID?)` y `classSession` opcional en los dos DTO de petición, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [ ] 2.1 `CLASS_SESSION_NOT_FOUND(404)` en `ErrorCode` y la función común de `details.activeSession` extraída de
  `ClassSession.start` (#15). Verificar con `ErrorCodeTest` y con los tests de `ClassSession` de #15 en verde.
- [ ] 2.2 `ClassSessionRequest` (`Unspecified`, `NoClass`, `Of`) con `fingerprintPart()` y `ensureAllowedWith(active)`
  (design.md §2). Verificar con tests: sin clase en curso, todas permitidas; con clase en curso, `Unspecified` y
  `Of(active.id)` permitidas, `NoClass` y `Of(otra)` lanzan `CLASS_SESSION_ALREADY_ACTIVE` con `details.activeSession`.
- [ ] 2.3 `Entry.register(…, classSession, requested, now)` y `registrationFingerprint()` con la parte de la clase solo
  si se indicó. Verificar con tests: toma el `id` de la clase; huella sin `classSession` idéntica a la de #28; distinta
  con `Of(a)`, `Of(b)` y `NoClass`; `occurredAt` es `now` también con una clase finalizada antes de `now`; los tests de
  #18 adaptados al parámetro nuevo siguen en verde.
- [ ] 2.4 `EntryEdit.classSession` (`Keep` / `MoveTo`), `Entry.edit` con el cambio de clase y
  `Entry.ensureClassChangeAllowed(target, active)`. Verificar con tests: mover cambia `classSessionId` y `updatedAt`,
  no `occurredAt` ni `createdAt`; mover a la misma clase devuelve la misma instancia; con clase en curso, mover a otra,
  a la en curso o a ninguna lanza `CLASS_SESSION_ALREADY_ACTIVE`, y «la misma clase» no lanza.

## 3. Casos de uso (`application`)

- [ ] 3.1 `RegisterEntryCommand` con `classSession: ClassSessionRequest` y `RegisterEntryHandler` según design.md §3
  (reintento primero, `lockOwner`, `findActive`, regla, `findById`, reloj después del bloqueo). Verificar con tests
  MockK + Instancio: reintento con la misma huella devuelve la entrada sin bloquear ni comprobar la regla; clase en
  curso con `Unspecified` u `Of(active.id)` → entrada en ella; con `NoClass` u `Of(otra)` → `409` sin insertar; sin
  clase en curso, `Of(id)` de una clase del propietario → entrada en ella, y no encontrada → `CLASS_SESSION_NOT_FOUND`
  sin insertar; `verifyOrder` de `lockOwner` antes de `findActive` y del reloj.
- [ ] 3.2 `EditEntryCommand` con la clase y `EditEntryHandler` según design.md §3. Verificar con tests: sin
  `classSession` no toma `lockOwner` ni consulta clases; con `classSession` toma `lockOwner` antes de `findForUpdate`;
  `ENTRY_NOT_FOUND` primero; misma clase sin consultar `findActive` ni `update`; clase en curso → `409` sin `update`;
  destino no encontrado → `CLASS_SESSION_NOT_FOUND` sin `update` aunque la petición traiga otros campos; mover a otra
  clase o a ninguna → `update` con la clase nueva.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 `classSessionId` en el método `@MappingTarget` de `EntryMapper` que usa `EntryPostgresqlAdapter.update`.
  Verificar con `EntryRepositoryIT`: `update` cambia `class_session_id` (a otra clase y a `NULL`) y deja igual
  `occurred_at`, `created_at`, `owner_id`, `idempotency_key` y `request_fingerprint`. Sin migración Flyway: no aplica.

## 5. API REST (`api-rest`)

- [ ] 5.1 `EntryRestMapper`: `ClassSessionAssignmentDTO?` a `ClassSessionRequest` en el alta y al cambio de clase en la
  edición (design.md §5). Verificar con `EntriesControllerTest`: sin `classSession`, `{ "id": null }` y `{ "id": "<uuid>" }`
  llegan como `Unspecified`, `NoClass` y `Of`; `{}` y `{ "id": "abc" }` → `400 VALIDATION_ERROR`; `409` con
  `details.activeSession` y `404 CLASS_SESSION_NOT_FOUND` salen en Problem Details, en el alta y en la edición.

## 6. Integración (`boot`)

- [ ] 6.1 Ampliar `EntriesIT` con los escenarios de alta de `specs/entries/spec.md`: clase pasada, «sin clase»
  explícito, clase en curso indicada, otra clase y «sin clase» con clase en curso (`409` y ninguna fila nueva), clase de
  otro propietario e inexistente (`404`), `{}` y `abc` (`400`), `occurredAt` posterior al fin de la clase elegida, y
  reintentos (misma clase → `200`; otra clase → `409 IDEMPOTENCY_KEY_REUSED`; tras empezar una clase → `200` con la
  entrada original). Actualizar el escenario de #18 «El cliente intenta elegir la clase» a `409`. Verificar que
  `EntriesIT` pasa.
- [ ] 6.2 Casos de edición en `EntriesIT`: mover a otra clase y comprobar con `GET /api/class-sessions/{id}/entries`
  que aparece en la de destino y no en la anterior; quitar la clase; asignar a una entrada sin clase; misma clase sin
  mover `updatedAt`; destino de otro propietario con `explanation` (`404` y nada cambia); con clase en curso, mover,
  sacar y meter (`409`) y editar solo el texto (`200`); `occurredAt` y `createdAt` intactos. Verificar que pasa.
- [ ] 6.3 Test de concurrencia: empezar una clase y mover una entrada a la vez. Verificar que, o la entrada se movió y
  la clase empezó después, o el `PATCH` responde `409` y la entrada conserva su clase; nunca queda movida con la clase
  ya en curso.

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#77 actualizado, incluido «Los datos se filtran siempre por el propietario autenticado».
  «Migraciones Flyway» y «QueryDSL para búsquedas» no aplican: no cambia el esquema ni hay búsquedas nuevas.
