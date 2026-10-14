## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#9)

- [x] 1.1 Crear `v1/components/entries/components.yml` con `RegisterEntryRequest`, `Entry` y el parámetro
  `IdempotencyKey`, y `v1/services/entries/entries.yml` con `POST` (`registerEntry`), sus respuestas y
  `security: [sessionCookie, csrfHeader]` (design.md §1). Registrar el tag `entries`, el path `/entries` y los esquemas
  en `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera `EntriesApi.registerEntry`
  con `idempotencyKey: UUID` y los DTO con sus anotaciones de validación, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Dominio

- [x] 2.1 `EntryId`, `EntryText` y `Explanation` en `domain/entry`, con `EntryTextGenerator` y `ExplanationGenerator`
  registrados en `DomainInstancioServiceProvider`. Verificar con tests: recorte de espacios, vacío o solo espacios
  rechazado, límites de 500 y 2000 caracteres, y explicación en blanco → `null`.
- [x] 2.2 `IdempotencyKey` y `RequestFingerprint` en `domain/idempotency` (design.md §2). Verificar con tests: mismas
  partes, misma huella; `("ab", "c")` y `("a", "bc")` dan huellas distintas; `null` y `""` también; 64 caracteres
  hexadecimales.
- [x] 2.3 Agregado `Entry` con `register`, `isPending` y `registrationFingerprint()`. Verificar con tests: tres fechas
  iguales a `now` truncado a microsegundos, `id` nuevo en cada alta, pendiente sin explicación y no pendiente con ella,
  y huella igual para el mismo contenido con otro espaciado.
- [x] 2.4 `IDEMPOTENCY_KEY_REUSED(409)` en `ErrorCode`. Verificar con `ErrorCodeTest`.

## 3. Caso de uso (`application`)

- [x] 3.1 Puerto `ports/output/entry/EntryRepository` (`insertIfAbsent` y `findByIdempotencyKey`) y `IdempotentEntry`.
  Verificar que el módulo compila sin dependencias web.
- [x] 3.2 `RegisterEntryCommand`, `RegisterEntryUseCase` y `RegisterEntryHandler` (transaccional, con `CurrentOwner` y
  `Clock`) según design.md §3. Verificar con tests MockK + Instancio: alta nueva → `replayed = false` con el propietario
  y la fecha del reloj; clave existente con la misma huella → la entrada guardada y `replayed = true`; con otra huella →
  `IDEMPOTENCY_KEY_REUSED`; sin sesión, el `UNAUTHENTICATED` de `CurrentOwner` se propaga sin tocar el repositorio.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migración `V<AAAAMMDDHHmm>__create_entry.sql` (design.md §5), con marca posterior a las de
  `11-acceso-sesion`. Verificar con `DatabaseMigrationIT` y Hibernate en `validate`.
- [x] 4.2 `EntryDb`, `EntryMapper` (y los métodos nuevos de `ValueObjectMapper`), `EntryJpaRepository` y
  `EntryPostgresqlAdapter`. Verificar con `EntryRepositoryIT` en `boot` (Testcontainers): inserta y devuelve `true`; la
  misma clave del mismo propietario no inserta y devuelve `false`; la misma clave de otro propietario sí inserta;
  `findByIdempotencyKey` devuelve la entrada con sus fechas exactas y su huella.

## 5. API REST (`api-rest`)

- [x] 5.1 `EntriesController` y `EntryRestMapper` (design.md §4). Verificar con `EntriesControllerTest`
  (`@WebMvcTest`): `201` con el cuerpo de `Entry` y `explanation: null`; `200` cuando el caso de uso responde
  `replayed`; `400 VALIDATION_ERROR` con `errors` para `originalText` y `correctedText` en blanco y para una
  `explanation` de 2001 caracteres; `409 IDEMPOTENCY_KEY_REUSED`.
- [x] 5.2 `GlobalExceptionHandler`: cabecera obligatoria que falta o no se puede convertir → `400 VALIDATION_ERROR` con
  `field` igual al nombre de la cabecera. Verificar en `EntriesControllerTest` (sin `Idempotency-Key` y con
  `Idempotency-Key: abc`) y mantener `GlobalExceptionHandlerTest` en verde.

## 6. Tests de integración (`boot`)

- [x] 6.1 Ampliar `AuthClient` con un `post(path, session, body, headers)` que añada la cookie y la cabecera CSRF.
  Verificar que `AuthIT` sigue en verde.
- [x] 6.2 `EntriesIT` (`@IntegrationTest`, claves nuevas en cada test). Verificar cada escenario de
  `specs/entries/spec.md`: alta con y sin explicación, espacios, campos en blanco y largos, `occurredAt` del cuerpo
  ignorado, reintento con `200` y una sola fila, misma clave con otro contenido (`409` y fila sin cambios), peticiones
  simultáneas con la misma clave (una fila), sin clave, clave de otro propietario (insertada antes por SQL), propiedad
  desconocida, sin sesión (`401`) y sin CSRF (`403`).

## 7. Cierre

- [x] 7.1 `./mvnw verify` en verde (Spotless, ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#28 actualizado. «QueryDSL para búsquedas» no aplica: este change no busca entradas.
