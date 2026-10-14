## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#6)

- [x] 1.1 Añadir `classSessionId` (requerido, `uuid`, anulable) a `Entry` en `v1/components/entries/components.yml`;
  `ClassSessionEntries` a `v1/components/class-sessions/components.yml`, y
  `v1/services/class-sessions/class-sessions-entries.yml` con `get` (`listClassSessionEntries`, tag `class-sessions`,
  `{id}` `uuid`) y sus respuestas `200`, `400`, `401`, `404` y `500` (design.md §2). Registrar el path
  `/class-sessions/{id}/entries` y el esquema en `openapi-rest.yml`. Verificar que
  `./mvnw -pl api-rest -am generate-sources` genera `ClassSessionsApi.listClassSessionEntries`,
  `ClassSessionEntriesDTO` y `EntryDTO.classSessionId`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [x] 2.1 `Entry` con `classSessionId: ClassSessionId?` y `Entry.register(…, activeSession, now)` (design.md §3).
  Verificar con tests: con clase en curso toma su `id`; sin ella, `null`; rechaza una clase finalizada o de otro
  propietario; `registrationFingerprint()` es igual con y sin clase.
- [x] 2.2 `EntryCounts` con `EntryCounts.of(entries)` en `domain/entry`. Verificar con tests: lista vacía → `0` y `0`;
  cuatro entradas → `4` errores y `0` mejoras.

## 3. Casos de uso (`application`)

- [x] 3.1 `RegisterEntryHandler`: `lockOwner`, `findActive` y, después, el reloj y `Entry.register` con la clase en
  curso (design.md §4). Verificar con tests MockK + Instancio: bloquea antes de leer la clase y antes de pedir la hora
  (`verifyOrder`); con clase en curso la entrada lleva su `id`; sin ella, `null`; el reintento con la misma clave
  devuelve la entrada guardada con su clase; los tests de #28 siguen en verde.
- [x] 3.2 `EntryRepository.findByClassSession(ownerId, classSessionId)` y el read model
  `readmodels/ClassSessionEntries`. Verificar que `application` compila sin dependencias web.
- [x] 3.3 `ListClassSessionEntriesQuery`, `ListClassSessionEntriesUseCase` y `ListClassSessionEntriesHandler`
  (design.md §4). Verificar con tests: clase del propietario → entradas en el orden del repositorio y contadores de
  `EntryCounts`; `findById` sin resultado → `RESOURCE_NOT_FOUND` sin consultar las entradas.
- [x] 3.4 Comprobar que `StartClassSessionHandler` (#15) toma la hora después de `lockOwner`; si no, moverla y cubrirlo
  con su test (design.md, Risks).

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migración `V<AAAAMMDDHHmm>__add_class_session_to_entry.sql` (design.md §5), con marca posterior a las de #15
  y #28. Verificar con `DatabaseMigrationIT` y con Hibernate en `validate`.
- [x] 4.2 `EntryDb.classSessionId`, `EntryMapper`, la columna en la inserción nativa de `insertIfAbsent` y
  `findByOwnerIdAndClassSessionIdOrderByOccurredAtDescCreatedAtDesc` en el adaptador. Verificar con `EntryRepositoryIT`
  (Testcontainers): guarda y lee la clase de una entrada y `null`; `findByClassSession` devuelve solo las de esa clase
  y ese propietario, de la más reciente a la más antigua; la clave ajena rechaza una clase inexistente.

## 5. API REST (`api-rest`)

- [x] 5.1 `ClassSessionsController.listClassSessionEntries` y los mappers (design.md §6). Verificar con tests de
  controlador: `200` con `errorCount`, `improvementCount` y `entries` con `classSessionId`; lista vacía; `404`
  `RESOURCE_NOT_FOUND`; `400` `VALIDATION_ERROR` con `id` `abc` (ampliando `handleTypeMismatch` a variables de ruta si
  hace falta). `EntriesControllerTest` comprueba `classSessionId` en la respuesta del alta.

## 6. Integración (`boot`)

- [x] 6.1 Ampliar `EntriesIT` con los escenarios de `specs/entries/spec.md`: alta con clase en curso, sin ella, con
  `classSessionId` en el cuerpo (se ignora), con la clase en curso de otro propietario, y reintento tras finalizar la
  clase (finalizada por SQL). Verificar que `EntriesIT` pasa.
- [x] 6.2 `ClassSessionEntriesIT` (`@IntegrationTest`, vacía `entry` y `class_session` antes de cada test) con los
  escenarios de `specs/class-sessions/spec.md`: orden por fecha, clase recién empezada, clase finalizada, solo las
  entradas de esa clase, contadores, `404` de otro propietario y de un `id` inexistente, `400` y `401`. Incluye un
  flujo completo: empezar clase, registrar dos entradas con `POST /api/entries` y consultarlas.
- [x] 6.3 Test de concurrencia: con una clase en curso, «Finalizarla y empezar otra» y un alta a la vez. Verificar que
  la entrada queda en una de las dos clases y que su `occurredAt` no es posterior al fin de la anterior ni anterior al
  inicio de la nueva.

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#18 actualizado, incluido «Los datos se filtran siempre por el propietario autenticado». «QueryDSL
  para búsquedas» no aplica: es una lista fija por clase.
