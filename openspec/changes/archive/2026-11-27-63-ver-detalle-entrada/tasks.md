## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#20)

- [x] 1.1 Añadir `EntryDetail` a `v1/components/entries/components.yml` y `get` (`getEntry`) a
  `v1/services/entries/entries-detail.yml`, con las respuestas `200`, `400`, `401`, `404` y `500` de design.md §1.
  Registrar `EntryDetail` en `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `EntriesApi.getEntry(id: UUID)` y `EntryDetailDTO` con `entry: EntryDTO` y `classSession: ClassSessionDTO?`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores. Si `classSession` no se genera
  anulable, aplicar la alternativa de design.md §1 y anotarlo en la PR.

## 2. Caso de uso (`application`)

- [x] 2.1 Puerto `EntryRepository.findById(ownerId, id): Entry?` y read model `readmodels/entry/EntryDetail`
  (design.md §2). Verificar que `application` compila sin dependencias web.
- [x] 2.2 `GetEntryQuery`, `GetEntryUseCase` y `GetEntryHandler` en `ports/input/queries/getentry` (design.md §2).
  Verificar con tests MockK + Instancio: con clase busca `classSessionRepository.findById` con el propietario de
  `CurrentOwner` y la devuelve; sin clase no la busca y devuelve `null`; entrada inexistente → `FunctionalException`
  `ENTRY_NOT_FOUND` sin leer clases ni etiquetas; las etiquetas vienen de `TaggedEntries.of`.

## 3. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 3.1 `EntryJpaRepository.findByIdAndOwnerId` y `EntryPostgresqlAdapter.findById` (design.md §3). Verificar con
  `EntryRepositoryIT` (Testcontainers): devuelve la entrada con sus etiquetas y su clase; devuelve `null` para la
  entrada de otro propietario y para un id inexistente; no bloquea la fila (una edición concurrente no espera).

## 4. API REST (`api-rest`)

- [x] 4.1 `EntriesController.getEntry` y `EntryRestMapper.toDto(EntryDetail)` usando `ClassSessionRestMapper`
  (design.md §4). Verificar con tests de controlador: `200` con `entry` igual a la de `editEntry` y `classSession` con
  `id`, `title`, `note`, `startedAt` y `endedAt`; `classSession` `null` sin clase; `404` `ENTRY_NOT_FOUND` en Problem
  Details; `400` `VALIDATION_ERROR` con `field` `id` para `GET /api/entries/abc`.

## 5. Integración (`boot`)

- [x] 5.1 `EntryDetailIT` (`@IntegrationTest`, vacía `entry_tag`, `entry` y `class_session` antes de cada test) con
  los escenarios de `specs/entries/spec.md`: entrada completa con etiquetas ordenadas; la misma entrada tras un
  `PATCH` (comparación campo a campo con su respuesta); entrada pendiente; explicación de 2000 caracteres; entrada de
  una clase finalizada sin título, de la clase en curso y sin clase; título de la clase cambiado con
  `PATCH /api/class-sessions/{id}`; entrada de otro propietario (insertada por SQL); UUID inexistente; `abc`; sin
  sesión.

## 6. Cierre

- [x] 6.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#63 actualizado, incluido «Los datos se filtran siempre por el propietario autenticado».
  «Reglas de negocio en `domain`» y «Migraciones Flyway» no aplican: el dominio no cambia y no hay cambios de esquema.
