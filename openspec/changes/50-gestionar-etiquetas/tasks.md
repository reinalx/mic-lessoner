## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#16)

- [x] 1.1 En `v1/components/tags/components.yml`, añadir `TagOverview`, `TagNameRequest`, `TagNameConflictProblem` y el
  parámetro `TagId`; cambiar la respuesta de `GET /tags` a `TagOverview[]` y añadir `POST` (`createTag`) en
  `tags.yml`; crear `tags-detail.yml` (`renameTag`, `deleteTag`) y `tags-deleted.yml` (`listDeletedTags`); registrar
  paths y esquemas en `openapi-rest.yml` (design.md §1). Verificar que
  `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml` no da errores y que
  `./mvnw -pl api-rest -am generate-sources` genera los cinco métodos en `TagsApi`.

## 2. Dominio

- [x] 2.1 `TagName`: recorte, espacios interiores reducidos y 1–30 caracteres; ajustar su `DomainGenerator`.
  Verificar con `TagNameTest`: «  Inglés   de oficina » → «Inglés de oficina», 30 vale, 31 y solo espacios fallan.
- [x] 2.2 `Tag` con `deletedAt`, `isDeleted`, `rename`, `delete(now)`, `recover()` y `Tag.create(ownerId, name, now)`
  con `SLATE` (design.md §2 y §3). Verificar con tests: `delete` dos veces conserva la primera fecha, `recover` quita
  la marca y conserva nombre y color, `rename` no cambia color ni `createdAt`.
- [x] 2.3 `TagAssignment.missing(requested, found, kept)`. Verificar con tests: id inexistente, eliminada no
  conservada → falta; eliminada conservada y activas → no faltan.
- [x] 2.4 `ClassSessionSummary.topTags` sin etiquetas eliminadas. Verificar con un test del escenario «Etiqueta
  eliminada» de la spec `class-sessions`.
- [x] 2.5 `TAG_NAME_IN_USE(409)` y `TAG_NAME_DELETED(409)` en `ErrorCode`. Verificar con `ErrorCodeTest`.

## 3. Casos de uso (`application`)

- [x] 3.1 Ampliar `TagRepository` (`findById`, `findByName`, `save`, `countEntries`, `findUsages(ownerId, deleted)`)
  y `TaggedEntries.assignable(ownerId, ids, kept)`; `RegisterEntryHandler` usa `assignable` y `EditEntryHandler` le
  pasa `kept = entry.tagIds` (design.md §4). Verificar con tests MockK + Instancio: alta con una eliminada →
  `TAG_NOT_FOUND` sin `insertIfAbsent`; edición que mantiene una eliminada que ya tenía → guarda; que la añade →
  `TAG_NOT_FOUND` sin `update`.
- [x] 3.2 Comando `createtag`. Verificar con tests: nombre nuevo → guarda con `SLATE` y `recovered = false`; nombre de
  eliminada en otras mayúsculas o sin tildes → `recover`, mismo id y nombre original, recuento y `recovered = true`; nombre en uso →
  `TAG_NAME_IN_USE` con `details.tagId` y `details.name`, sin guardar.
- [x] 3.3 Comando `renametag`. Verificar con tests: renombra y devuelve recuento; mismo tag con otras mayúsculas o tildes vale;
  nombre de otra activa → `TAG_NAME_IN_USE`; de otra eliminada → `TAG_NAME_DELETED`; tag inexistente o eliminado →
  `TAG_NOT_FOUND`; en los errores no se llama a `save`.
- [x] 3.4 Comando `deletetag`. Verificar con tests: marca con la fecha del `Clock`; ya eliminada → no guarda;
  inexistente → `TAG_NOT_FOUND`.
- [x] 3.5 Consultas `listtags` (devuelve `TagUsage` de las activas en el orden de `TagRanking`) y `listdeletedtags`
  (eliminadas por nombre); `GetClassSessionSummaryHandler` carga también las eliminadas. Verificar con tests de
  handler.

## 4. Persistencia (`infrastructure/lessoner-postgresql`)

- [x] 4.1 Migración `V202612031000__manage_tags.sql` (`deleted_at` e índice único sobre `lessoner_fold(name)`,
  design.md §5). Verificar con `DatabaseMigrationIT`, Hibernate en `validate` y que insertar «Gramatica» junto a
  «Gramática» del mismo propietario viola el índice.
- [x] 4.2 `TagDb.deletedAt`, `TagMapper`, `TagJpaRepository` y `TagPostgresqlAdapter` con los métodos nuevos.
  Verificar con `TagRepositoryIT`: `findByName` sin distinguir mayúsculas ni tildes («gramatica» encuentra «Gramática») e incluyendo eliminadas, `findUsages` separa
  activas y eliminadas, el recuento ignora entradas en la papelera, y no hay fugas entre propietarios.
- [x] 4.3 Filtro por etiquetas sin eliminadas en `EntryPostgresqlAdapter`. Verificar con un IT: filtrar por una
  etiqueta eliminada devuelve `0` entradas y por una recuperada vuelve a devolverlas.

## 5. API REST

- [x] 5.1 `TagsController` (`listTags`, `listDeletedTags`, `createTag` con `201`/`200`, `renameTag`, `deleteTag`) y
  `TagRestMapper` a `TagOverviewDTO`. Verificar con `TagsControllerTest`: códigos, cuerpo y mapeo de cada caso.

## 6. Integración y cierre

- [x] 6.1 Ampliar `TagsIT` en `boot` con los escenarios de la spec `tags` (crear, nombre en uso, recuperar con sus
  entradas, renombrar del catálogo visto en las entradas, nombre de una eliminada, eliminar y que la entrada la
  conserve sin cambiar `pending`, eliminar dos veces, otro propietario, `403` sin CSRF, catálogo que no vuelve tras
  reiniciar el seed) y los de `entries` y `class-sessions` del change. Verificar que pasan con Testcontainers.
- [x] 6.2 `./mvnw verify` en verde (Spotless, ktlint y cobertura JaCoCo) y checklist de la issue actualizado.
