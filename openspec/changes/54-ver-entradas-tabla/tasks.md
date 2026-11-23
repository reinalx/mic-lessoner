## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#17)

- [ ] 1.1 Añadir `EntryPage` a `v1/components/entries/components.yml` y `get` (`listEntries`, parámetros `page` y
  `size`) a `v1/services/entries/entries.yml`, con las respuestas `200`, `400`, `401` y `500` de design.md §1.
  Registrar `EntryPage` en `openapi-rest.yml`. Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `EntriesApi.listEntries` con `@Min`/`@Max` en `page` y `size` y `EntryPageDTO`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Casos de uso (`application`)

- [ ] 2.1 Puerto `EntryRepository.findPage(ownerId, page, size): SearchResult<Entry>`. Verificar que `application`
  compila sin dependencias web.
- [ ] 2.2 `ListEntriesQuery`, `ListEntriesUseCase` y `ListEntriesHandler` en `ports/input/queries/listentries`
  (design.md §3). Verificar con tests MockK + Instancio: devuelve los elementos en el orden de `findPage` con sus
  etiquetas de `TaggedEntries` y los mismos `totalElements`, `totalPages`, `page` y `size`; una sola llamada a
  `TaggedEntries.of` con las entradas de la página; filtra por el propietario de `CurrentOwner`.

## 3. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 3.1 Migración `V<AAAAMMDDHHmm>__add_entry_owner_occurred_at_index.sql` (design.md §5). Verificar con
  `DatabaseMigrationIT` y con Hibernate en `validate`.
- [ ] 3.2 `EntryPostgresqlAdapter.findPage` con QueryDSL en tres sentencias y el predicado `listedBy` (design.md §4).
  Verificar con `EntryRepositoryIT` (Testcontainers): orden por `occurred_at`, `created_at` e `id` descendentes con
  empates en `occurred_at` y en `created_at`; `totalElements` y `totalPages`; 45 entradas en 3 páginas de 20 sin
  repeticiones; página más allá de la última vacía; cada entrada con sus etiquetas; no trae ni cuenta entradas de otro
  propietario; tres sentencias por página con datos y dos con la página vacía, contadas con el `Statistics` de
  Hibernate.

## 4. API REST (`api-rest`)

- [ ] 4.1 `EntriesController.listEntries` y `EntryRestMapper.toPageDto` (design.md §6). Verificar con tests de
  controlador: `200` con `items` como los de `registerEntry` (incluidos `pending`, `tags` y `classSessionId`) y los
  cuatro campos de paginación; valores por defecto `page=0` y `size=20`; `400 VALIDATION_ERROR` con `size=0`,
  `size=51`, `page=-1` y `page=abc`.

## 5. Integración (`boot`)

- [ ] 5.1 `EntryListIT` (`@IntegrationTest`, vacía `entry_tag`, `entry` y `class_session` antes de cada test) con los
  escenarios de `specs/entries/spec.md`: entradas de una clase finalizada, de la clase en curso y sin clase (registradas
  con `POST /api/entries`); orden con entradas de hoy, ayer y el 3 de octubre (con `Clock` fijo); misma `occurredAt`;
  entrada pendiente y completa con etiquetas ordenadas por nombre; sin entradas; 45 entradas en 3 páginas;
  25 entradas sin parámetros; página más allá de la última; entradas de otro propietario (insertadas por SQL); `400` y
  `401`.
- [ ] 5.2 En el mismo IT, comparar cada elemento del listado con la respuesta del `POST /api/entries` o del
  `PATCH /api/entries/{id}` que la dejó así. Verificar que coinciden todos los campos.

## 6. Cierre

- [ ] 6.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#54 actualizado, incluidos «Los datos se filtran siempre por el propietario autenticado» y
  «Migraciones Flyway incluidas». Dominio sin cambios: `Entry.isPending` y `Tag.BY_NAME` ya existen y tienen tests.
