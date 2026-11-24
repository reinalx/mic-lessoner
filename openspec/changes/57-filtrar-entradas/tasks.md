## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#18)

- [ ] 1.1 Rama apilada sobre la de reinalx/mic-lessoner#40. Añadir al `get` de `v1/services/entries/entries.yml`
  `occurredFrom`, `occurredTo`, `timeZone`, `type`, `tagId` y `classSession` y actualizar las descripciones de
  `listEntries` y `EntryPage.totalElements` (design.md §1). Verificar que `./mvnw -pl api-rest -am generate-sources`
  genera `EntriesApi.listEntries` con los parámetros nuevos (`LocalDate`, `EntryTypeDTO`, `List<UUID>` con `@Size`,
  `String` con `@Pattern`) y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores.

## 2. Reglas y casos de uso (`domain`, `application`)

- [ ] 2.1 `OccurrencePeriod` en `domain/entry` (design.md §3). Verificar con tests unitarios: `from` y `to` del mismo
  día dan un día entero; solo `from` deja `end` vacío y solo `to` deja `start` vacío; en `Europe/Madrid` el 25 de
  octubre de 2026 (cambio de hora) dura 25 horas; `require` falla sin fechas y con `to` anterior a `from`.
- [ ] 2.2 `ClassSessionFilter` y los campos nuevos de `EntryFilters` (design.md §3). Verificar con tests MockK +
  Instancio de `ListEntriesHandler` que los filtros recibidos llegan tal cual a `findPage` con el propietario de
  `CurrentOwner`, y que `application` compila sin dependencias web.

## 3. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 3.1 `listedBy` con `occurredIn`, tipo, `taggedWithAny` e `inClassSession` (design.md §4). Verificar con
  `EntryRepositoryIT` (Testcontainers): periodo con entradas justo antes, en y justo después de los límites (incluido
  `occurred_at` exactamente a medianoche); cada tipo; etiquetas con «cualquiera», una entrada con dos etiquetas pedidas
  una sola vez en la página y en el recuento, y una etiqueta inexistente sin resultados; una clase, `None` y una clase
  inexistente; combinación de todos con `pending`; orden de #54 con filtros; 45 filtradas en 3 páginas de 20 sin
  repetir; `count` igual a `totalElements` en cada caso; entradas de otro propietario y eliminadas fuera; la condición
  de etiquetas es un `exists` sobre `entry_tag` en el SQL registrado.
- [ ] 3.2 Sin migración (design.md §5). Verificar con `DatabaseMigrationIT` y Hibernate en `validate` que el esquema
  no cambia, y con `EXPLAIN` en el IT de una consulta con periodo que usa `ix_entry_owner_occurred_at`.

## 4. API REST (`api-rest`)

- [ ] 4.1 Extraer `regionZone` de `ClassSessionsController` a una función compartida de `api-rest` sin cambiar su
  comportamiento. Verificar que los tests de `ClassSessionsController` siguen en verde.
- [ ] 4.2 `EntriesController.listEntries` con los parámetros nuevos y `EntryRestMapper.toFilters` (design.md §2 y §6).
  Verificar con tests de controlador: cada parámetro llega a `EntryFilters` (`none` → `None`, uuid → `Of`, sin
  parámetros → filtros vacíos); `400 VALIDATION_ERROR` con el campo en `errors` para `occurredTo` anterior a
  `occurredFrom`, fecha sin `timeZone`, `timeZone=Marte/Olympus`, `occurredFrom=2026-13-45`, `type=TYPO`,
  `tagId=abc`, 51 `tagId` y `classSession=ayer`; `timeZone` sin fechas no da error.

## 5. Integración (`boot`)

- [ ] 5.1 `EntryFiltersIT` (`@IntegrationTest`, vacía `entry_tag`, `entry` y `class_session` antes de cada test) con
  los escenarios de `specs/entries/spec.md`: entradas registradas con `POST /api/entries` en una clase terminada, en la
  clase en curso y sin clase, de los dos tipos, con distintas etiquetas y con `occurredAt` en los límites de octubre en
  `Europe/Madrid`; cada filtro solo, todos combinados, por páginas, sin resultados, entradas de otro propietario
  (insertadas por SQL), una entrada eliminada que no sale (solo si el borrado de #43 ya está en la base de la rama), sin filtros idéntico a #54, y los `400`
  y `401`.

## 6. Cierre

- [ ] 6.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#57 actualizado, incluidos «Los datos se filtran siempre por el propietario autenticado» y
  «Migraciones Flyway incluidas, si aplica» (no aplica, design.md §5).
