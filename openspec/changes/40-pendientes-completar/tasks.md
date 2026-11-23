## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#13)

- [ ] 1.1 Rama apilada sobre la de reinalx/mic-lessoner#54. Añadir `pending` al `get` de
  `v1/services/entries/entries.yml`, crear `v1/services/entries/entries-pending-count.yml` y añadir
  `PendingEntryCount` a `v1/components/entries/components.yml`, registrándolo todo en `openapi-rest.yml` (design.md
  §1). Verificar que `./mvnw -pl api-rest -am generate-sources` genera `EntriesApi.listEntries` con `pending`,
  `EntriesApi.countPendingEntries` y `PendingEntryCountDTO`, y que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Reglas de negocio (`domain`)

- [ ] 2.1 Sin cambios: la regla está en `Entry.isPending` con sus tests de #47. Verificar que `EntryTest` cubre los
  cuatro casos (sin explicación, sin etiquetas, sin ambas, completa) y añadir el que falte.

## 3. Casos de uso (`application`)

- [ ] 3.1 `EntryFilters` y `EntryRepository.count(ownerId, filters)`; `findPage` recibe `filters` (design.md §2).
  Verificar que `application` compila sin dependencias web.
- [ ] 3.2 `ListEntriesQuery` como `SearchQuery<EntryFilters>`. Verificar con tests MockK + Instancio del handler que
  pasa a `findPage` los filtros, la página y el tamaño recibidos y el propietario de `CurrentOwner`, y que el resto de
  la respuesta de #54 no cambia.
- [ ] 3.3 `CountPendingEntriesQuery`, `CountPendingEntriesUseCase` y `CountPendingEntriesHandler` en
  `ports/input/queries/countpendingentries`. Verificar con tests MockK que llama a `count` con el propietario de
  `CurrentOwner` y `EntryFilters(pending = true)` y devuelve su valor.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 4.1 `listedBy(ownerId, filters)` con `pendingOnly()` y `count` (design.md §3). Verificar con `EntryRepositoryIT`
  (Testcontainers): `pending=true` trae las entradas sin explicación, sin etiquetas y sin ambas, y no las completas;
  `pending=false` justo al revés; `count` coincide con `totalElements` en los tres casos (`true`, `false`, `null`); el
  orden con filtro es el de #54, con empates en `occurred_at` y `created_at`; 45 pendientes en 3 páginas de 20 no se
  repiten ni se pierden; no trae ni cuenta entradas de otro propietario; `count` es una única sentencia
  (`Statistics` de Hibernate) y la condición de etiquetas es un `not exists` sobre `entry_tag`.
- [ ] 4.2 Sin migración (design.md §5). Verificar con `DatabaseMigrationIT` y Hibernate en `validate` que el esquema
  no cambia.

## 5. API REST (`api-rest`)

- [ ] 5.1 `EntriesController.listEntries` con `pending` y `countPendingEntries` (design.md §4). Verificar con tests de
  controlador: `pending` llega a la consulta (`null` si falta); `200` con `{ "count": 3 }`; `400 VALIDATION_ERROR` con
  `pending=quizas`.

## 6. Integración (`boot`)

- [ ] 6.1 `PendingEntriesIT` (`@IntegrationTest`, vacía `entry_tag`, `entry` y `class_session` antes de cada test) con
  los escenarios de `specs/entries/spec.md`: entradas registradas con `POST /api/entries` en una clase terminada, en
  la clase en curso y sin clase, en los cuatro casos del criterio; `GET /api/entries?pending=true` (con `Clock` fijo
  para el 8 y el 13 de octubre) y por páginas; `GET /api/entries/pending/count`; completar una con
  `PATCH /api/entries/{id}` y comprobar que sale del filtro y baja el recuento; quitarle las etiquetas y comprobar que
  vuelve; entradas de otro propietario (insertadas por SQL); `GET /api/entries` sin `pending` idéntico al de #54;
  `400` y `401`.
- [ ] 6.2 En el mismo IT, para cada entrada del propietario comparar su `pending` en `GET /api/entries` con su
  presencia en `pending=true`, y el recuento con `totalElements`. Verificar que coinciden siempre.

## 7. Cierre

- [ ] 7.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#40 actualizado, incluidos «Los datos se filtran siempre por el propietario autenticado» y
  «Migraciones Flyway incluidas, si aplica» (no aplica).
