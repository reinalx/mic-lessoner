## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#12)

- [x] 1.1 Añadir a `v1/components/entries/components.yml` el esquema `EditEntryRequest` y el parámetro `EntryId`, crear
  `v1/services/entries/entries-detail.yml` con `PATCH` (`editEntry`), sus respuestas y `security` con `sessionCookie`
  y `csrfHeader` (design.md §1), y registrar el path `/entries/{id}` y el esquema en `openapi-rest.yml`. Verificar que
  `./mvnw -pl api-rest -am generate-sources` genera `EntriesApi.editEntry(id: UUID, editEntryRequestDTO)` con los
  campos opcionales y sus anotaciones de validación, y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml`
  no da errores.

## 2. Dominio

- [x] 2.1 `EntryEdit` y `ExplanationEdit` (`Keep` / `Replace`) en `domain/entry`, y `Entry.edit(edit, now)` según
  design.md §2. Verificar con tests: cambia cada campo por separado y varios a la vez; recorta espacios; `Replace(null)`
  quita la explicación; `isPending` pasa a `false` al completar y a `true` al quitar la explicación; sin cambios
  devuelve la misma entrada con el mismo `updatedAt`; con cambios, `updatedAt` es `now` truncado a microsegundos;
  `occurredAt`, `createdAt`, `id`, `ownerId` y la huella del alta no cambian nunca.
- [x] 2.2 `ENTRY_NOT_FOUND(404)` en `ErrorCode`. Verificar con `ErrorCodeTest`.

## 3. Caso de uso (`application`)

- [ ] 3.1 `findForUpdate(ownerId, id)` y `update(entry)` en `ports/output/entry/EntryRepository`. Verificar que el
  módulo compila sin dependencias web.
- [ ] 3.2 `EditEntryCommand`, `EditEntryUseCase` y `EditEntryHandler` (transaccional, con `CurrentOwner` y `Clock`)
  según design.md §3. Verificar con tests MockK + Instancio: entrada no encontrada → `ENTRY_NOT_FOUND` sin `update`;
  `explanation` `null` → `Keep` y en blanco → `Replace(null)`; sin cambios → sin `update`; con cambios → `update` con
  la fecha del reloj y la entrada devuelta; sin sesión, el `UNAUTHENTICATED` de `CurrentOwner` se propaga sin tocar el
  repositorio.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 `EntryJpaRepository.findForUpdate` (`@Lock(PESSIMISTIC_WRITE)`, por `id` y `ownerId`), el método
  `@MappingTarget` de `EntryMapper` y `findForUpdate` y `update` en `EntryPostgresqlAdapter` (design.md §4). Verificar
  con `EntryRepositoryIT` en `boot`: `findForUpdate` devuelve la entrada propia y `null` para la de otro propietario;
  `update` cambia frases, explicación y `updated_at`, y deja igual `occurred_at`, `created_at`, `owner_id`,
  `idempotency_key` y `request_fingerprint`. Sin migración Flyway: no aplica.

## 5. API REST (`api-rest`)

- [ ] 5.1 `EntriesController.editEntry` y el mapeo de `EditEntryRequestDTO` a `EditEntryCommand` en `EntryRestMapper`.
  Verificar con `EntriesControllerTest` (`@WebMvcTest`): `200` con el cuerpo de `Entry`; `400 VALIDATION_ERROR` con
  `errors` para `correctedText` en blanco, `originalText` de 501 caracteres y `explanation` de 2001; `404
  ENTRY_NOT_FOUND`; `{}` llega como comando sin cambios.
- [ ] 5.2 `GlobalExceptionHandler`: `id` de la ruta que no es un UUID → `400 VALIDATION_ERROR` con `field` `id`
  (design.md §4). Verificar en `EntriesControllerTest` con `PATCH /api/entries/abc` y mantener en verde
  `GlobalExceptionHandlerTest` y los casos de `Idempotency-Key` de #28.

## 6. Tests de integración (`boot`)

- [ ] 6.1 Ampliar `AuthClient` con un `patch(path, session, body)` que añada la cookie y la cabecera CSRF, como el
  `post` de #28. Verificar que `AuthIT` y `EntriesIT` siguen en verde.
- [ ] 6.2 Casos de edición en `EntriesIT` (`@IntegrationTest`), uno por escenario de `specs/entries/spec.md`: cada
  campo, los tres a la vez, espacios, quitar la explicación, `{}`, campos en blanco o largos (y nada cambia), `occurredAt`
  del cuerpo ignorado, completar la explicación (`pending` `false`) y quitarla (`true`), `updatedAt` que cambia y que no
  cambia sin cambios ni al repetir el `PATCH`, entrada de otro propietario (insertada por SQL) y que no existe (`404`),
  `id` que no es un UUID, sin sesión (`401`), sin CSRF (`403`), propiedad desconocida, dos ediciones simultáneas de
  campos distintos (las dos se conservan) y `POST` original repetido tras editar (`200` con la entrada editada y una sola
  fila).

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (Spotless, ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#37 actualizado. «Migraciones Flyway» y «QueryDSL para búsquedas» no aplican: no cambia el
  esquema ni hay búsquedas.
