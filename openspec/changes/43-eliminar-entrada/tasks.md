## 1. Contrato de API (primer commit tras el change; desbloquea reinalx/spa-lessoner#14)

- [ ] 1.1 Añadir `delete` (`deleteEntry`) a `v1/services/entries/entries-detail.yml` y crear
  `v1/services/entries/entries-restore.yml` con `post` (`restoreEntry`), registrado como `/entries/{id}/restore` en
  `openapi-rest.yml` (design.md §1). Verificar que `./mvnw -pl api-rest -am generate-sources` genera
  `EntriesApi.deleteEntry` y `EntriesApi.restoreEntry`, y que `npx @redocly/cli lint apis/openapi/lessoner/openapi-rest.yml`
  no da errores.

## 2. Casos de uso (`application`)

- [ ] 2.1 Métodos `markDeleted`, `purgeDeletedExcept` y `restore` en el puerto `EntryRepository` (design.md §4).
  Verificar que `application` compila sin dependencias web.
- [ ] 2.2 `DeleteEntryCommand`, `DeleteEntryUseCase` y `DeleteEntryHandler` en `ports/input/commands/deleteentry`.
  Verificar con tests MockK + Instancio: bloquea al propietario antes de marcar; marca con `clock.instant()` y purga las
  demás eliminadas; `ENTRY_NOT_FOUND` sin purgar si `markDeleted` devuelve `false`; usa el propietario de `CurrentOwner`.
- [ ] 2.3 `RestoreEntryCommand`, `RestoreEntryUseCase` y `RestoreEntryHandler` en `ports/input/commands/restoreentry`.
  Verificar con tests MockK + Instancio: devuelve la entrada con sus etiquetas de `TaggedEntries`; `ENTRY_NOT_FOUND` si
  `restore` devuelve `false`; bloquea al propietario.

## 3. Persistencia (`infrastructure/lessoner-postgresql`)

- [ ] 3.1 Migración `V<AAAAMMDDHHmm>__add_entry_deleted_at.sql` (`deleted_at TIMESTAMPTZ NULL`) y campo `deletedAt` en
  `EntryDb` con `@SQLRestriction("deleted_at is null")` (design.md §2 y §3). Verificar con `DatabaseMigrationIT` y con
  Hibernate en `validate`.
- [ ] 3.2 Sentencias nativas `markDeleted`, `purgeDeletedExcept`, `restore` y `findByOwnerIdAndIdempotencyKey` nativa,
  y su implementación en `EntryPostgresqlAdapter`. Verificar con `EntryRepositoryIT` (Testcontainers): marcar,
  repetir (sigue devolviendo `true` sin cambiar `deleted_at`), otro propietario (`false`), purga solo de las eliminadas
  del mismo propietario salvo la indicada (con sus `entry_tag`), restaurar devuelve la fila intacta (etiquetas, clase y
  fechas) y la idempotencia encuentra una entrada eliminada.
- [ ] 3.3 Verificar en `EntryRepositoryIT` y `TagRepositoryIT` que una
  entrada eliminada no sale en `findByClassSession`, `findByClassSessions` ni `findForUpdate`, y no cuenta en
  `findUsages`.

## 4. API REST (`api-rest`)

- [ ] 4.1 `EntriesController.deleteEntry` (`204`) y `restoreEntry` (`200` con `EntryRestMapper.toDto`) (design.md §5).
  Verificar con tests de controlador: `204` sin cuerpo; `200` con la forma de `editEntry`; `404 ENTRY_NOT_FOUND` desde
  el caso de uso; `400 VALIDATION_ERROR` con `field` `id` para `abc` en las dos rutas.

## 5. Integración (`boot`)

- [ ] 5.1 `EntryDeletionIT` (`@IntegrationTest`, vacía `entry_tag`, `entry` y `class_session` antes de cada test) con
  los escenarios de «Eliminar una entrada», «Deshacer la eliminación» y «Solo se puede deshacer la última eliminación»
  de `specs/entries/spec.md`, incluidos otro propietario (insertado por SQL), `401` sin sesión y `403` sin CSRF.
- [ ] 5.2 En el mismo IT, los escenarios de «Las entradas eliminadas no aparecen ni cuentan»: entradas y resumen de la
  clase, listado de clases, `GET /api/tags`, `PATCH` con `404`; y tras recuperar, que todo vuelve a ser como antes de
  eliminar (comparando las respuestas). Si #54 o #63 ya están en `main`, añadir sus lecturas a la comprobación.

## 6. Cierre

- [ ] 6.1 `./mvnw verify` en verde (tests, Spotless/ktlint y JaCoCo) y checklist de la definición de hecho de
  reinalx/mic-lessoner#43 actualizado, incluidos «Los datos se filtran siempre por el propietario autenticado» y
  «Migraciones Flyway incluidas». Dominio sin cambios (design.md §2), justificado en la PR.
