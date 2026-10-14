## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#5)

- [ ] 1.1 Crear `v1/components/class-sessions/components.yml` con `ClassSession`, `StartClassSessionRequest`,
  `UpdateClassSessionRequest` y `ClassSessionAlreadyActiveProblem` (design.md §1), y `v1/services/class-sessions/`
  con `class-sessions.yml` (`post`), `class-sessions-active.yml` (`get`) y `class-sessions-detail.yml` (`patch`), con
  sus respuestas y `security: [sessionCookie, csrfHeader]` en `post` y `patch`. Registrar el tag `class-sessions`, los
  paths y los esquemas en `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `ClassSessionsApi` con `startClassSession`, `getActiveClassSession` y `updateClassSession`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [ ] 2.1 `ClassSessionId`, `ClassSessionTitle` y `ClassSessionNote` (recorte, vacío → `null`, máximos de 120 y 1000),
  con su `DomainGenerator` para Instancio. Verificar con tests unitarios de cada invariante.
- [ ] 2.2 Agregado `ClassSession` con `start` (regla de una sola clase en curso y `details.activeSession`), `finish`,
  `describe` e `isActive`. Verificar con tests: empieza sin hora de fin; con otra en curso lanza
  `CLASS_SESSION_ALREADY_ACTIVE` con los datos de la activa (incluidos los `null`); `finish` fija la hora de fin y no
  admite una clase ya finalizada; `describe` no toca las horas.
- [ ] 2.3 Añadir `CLASS_SESSION_ALREADY_ACTIVE(409)` a `ErrorCode`. Verificar con `ErrorCodeTest` actualizado.

## 3. Casos de uso (`application`)

- [ ] 3.1 Puerto `ports/output/classsession/ClassSessionRepository` (`lockOwner`, `findActive`, `findById`, `save`).
  Verificar que el módulo compila sin dependencias web.
- [ ] 3.2 `StartClassSessionCommand`, `StartClassSessionUseCase` y `StartClassSessionHandler` (design.md §4). Verificar
  con tests MockK + Instancio: bloquea al propietario antes de leer; sin clase en curso crea con la hora del `Clock` y
  el propietario de `CurrentOwner`; con una en curso lanza `409` sin guardar; con `finishActive` guarda la anterior con
  hora de fin igual al inicio de la nueva y después la nueva.
- [ ] 3.3 `UpdateClassSessionCommand`, `UpdateClassSessionUseCase` y `UpdateClassSessionHandler`. Verificar con tests:
  actualiza título y nota de una clase en curso o finalizada, y lanza `RESOURCE_NOT_FOUND` si `findById` no la
  encuentra para ese propietario.
- [ ] 3.4 `GetActiveClassSessionQuery`, `GetActiveClassSessionUseCase` y `GetActiveClassSessionHandler`. Verificar con
  tests que devuelve la clase en curso del propietario o `null`.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 Migración `V<AAAAMMDDHHmm>__create_class_session.sql` (tabla, `CHECK` e índice único parcial de design.md §5).
  Verificar con `DatabaseMigrationIT` y con Hibernate en `validate`.
- [ ] 4.2 `ClassSessionDb`, `ClassSessionMapper`, `ClassSessionJpaRepository` y `ClassSessionPostgresqlAdapter`, con
  `lockOwner` sobre `pg_advisory_xact_lock`. Verificar con `ClassSessionRepositoryIT` (en `boot/persistence`, con
  Testcontainers): guarda y recupera título, nota y horas; `findActive` y `findById` no devuelven clases de otro
  propietario; el índice rechaza una segunda clase en curso del mismo propietario y admite una de otro.

## 5. API REST (`api-rest`)

- [ ] 5.1 `ClassSessionsController` implementa `ClassSessionsApi` con `ClassSessionRestMapper` (design.md §6).
  Verificar con tests de controlador: `201` con cuerpo y `Location`; `200` y `204` en `GET /active`; `200` en `PATCH`;
  `400` por longitud; `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE` y `details.activeSession`; `404` en `PATCH`.

## 6. Integración (`boot`)

- [ ] 6.1 `ClassSessionsIT` (`@IntegrationTest`, vacía `class_session` antes de cada test) con un cliente que envíe
  sesión y CSRF. Verificar los escenarios de `specs/class-sessions/spec.md`: empezar con `{}` y con título y nota
  recortados; `GET /active` con `200` y `204`; `409` con `details.activeSession` igual a la respuesta de `GET /active`;
  `finishActive` con y sin clase en curso (la anterior queda con fin igual al inicio de la nueva); dos `POST` en
  paralelo dan un `201` y un `409`; `PATCH` de una clase en curso, de una finalizada y quitando el título; `404` con un
  `id` inexistente y con una clase de otro propietario (insertada por SQL); `400` por longitud; `401` sin sesión y
  `403` sin CSRF.

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (tests, Spotless/ktlint y cobertura JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#15 actualizado, incluido «Los datos se filtran siempre por el propietario autenticado».
