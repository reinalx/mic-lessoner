## Context

- `entry` no tiene ningún estado de borrado. `entry_tag` tiene `ON DELETE CASCADE` hacia `entry`; `entry.class_session_id`
  es clave ajena a `class_session`.
- Todas las lecturas de entradas pasan hoy por `EntryDb` con JPA: `findByOwnerIdAndClassSessionIdOrderBy…` (entradas y
  resumen de una clase), `findByClassSessions` con QueryDSL (listado de clases), `findForUpdate` en JPQL (edición),
  `findByOwnerIdAndIdempotencyKey` (repetición del alta) y el recuento de usos de `TagJpaRepository.findUsages` en JPQL
  (orden de `GET /api/tags`). Solo las inserciones son SQL nativo.
- Changes en refinamiento que añaden lecturas de entradas: #54 (`findPage`, QueryDSL), #63 (`findById`), #40
  (pendientes) y las métricas (#67, #70, #73).
- Spring Boot 3.5 (Hibernate 6.6): `@SQLRestriction` disponible.
- `ClassSessionRepository.lockOwner` (bloqueo consultivo por propietario) ya serializa operaciones de un propietario.
- `GlobalExceptionHandler` ya traduce `FunctionalException(ENTRY_NOT_FOUND)` a `404` y un `id` no UUID a
  `400 VALIDATION_ERROR` con `field` `id` (lo prueba `editEntry_withIdThatIsNotAUuid_respondsBadRequestOnId`).

## Goals / Non-Goals

**Goals:**
- Contrato primero, del que depende reinalx/spa-lessoner#14.
- Que ninguna lectura, presente o futura, pueda devolver ni contar una entrada eliminada sin acordarse de filtrarla.
- Deshacer devuelve la entrada intacta: mismo `id`, etiquetas, clase y fechas.

**Non-Goals:**
- Temporizar «Deshacer» en el servidor (los 6 s son de la SPA).
- Papelera, borrado múltiple o purga programada.

## Decisions

### 1. Contrato de API

| Operación | `operationId` | Respuestas |
|---|---|---|
| `DELETE /api/entries/{id}` | `deleteEntry` | `204` · `400` (`VALIDATION_ERROR`, `field` `id`) · `401` · `403` · `404` (`ENTRY_NOT_FOUND`) · `500` |
| `POST /api/entries/{id}/restore` | `restoreEntry` | `200` `Entry` · `400` · `401` · `403` · `404` (`ENTRY_NOT_FOUND`) · `500` |

```yaml
# v1/services/entries/entries-detail.yml (junto al patch de #37)
delete:
  tags: [entries]
  operationId: deleteEntry
  summary: Delete an entry
  description: >
    Deletes an entry of the authenticated owner. Until the owner deletes another entry it can be restored with
    POST /entries/{id}/restore; deleting another one deletes it for good. Deleting an entry that is already deleted
    and still restorable answers 204 again.
  security:
    - sessionCookie: []
      csrfHeader: []
  parameters:
    - $ref: '../../components/entries/components.yml#/components/parameters/EntryId'
  responses:
    '204':
      description: The entry is deleted
    '400': { $ref: '../../components/errors/components.yml#/components/responses/BadRequest' }
    '401': { $ref: '../../components/errors/components.yml#/components/responses/Unauthorized' }
    '403': { $ref: '../../components/errors/components.yml#/components/responses/Forbidden' }
    '404':
      description: >
        The entry does not exist, belongs to another user or can no longer be restored (ENTRY_NOT_FOUND).
      content:
        application/problem+json:
          schema: { $ref: '../../components/errors/components.yml#/components/schemas/Problem' }
    '500': { $ref: '../../components/errors/components.yml#/components/responses/InternalServerError' }
```

```yaml
# v1/services/entries/entries-restore.yml → /entries/{id}/restore en openapi-rest.yml
post:
  tags: [entries]
  operationId: restoreEntry
  summary: Restore a deleted entry
  description: >
    Undoes the deletion of an entry of the authenticated owner and returns it exactly as it was. Only the last
    deleted entry can be restored. Restoring an entry that is not deleted returns it unchanged.
  security:
    - sessionCookie: []
      csrfHeader: []
  parameters:
    - $ref: '../../components/entries/components.yml#/components/parameters/EntryId'
  responses:
    '200':
      description: The restored entry
      content:
        application/json:
          schema: { $ref: '../../components/entries/components.yml#/components/schemas/Entry' }
    '400': { $ref: '../../components/errors/components.yml#/components/responses/BadRequest' }
    '401': { $ref: '../../components/errors/components.yml#/components/responses/Unauthorized' }
    '403': { $ref: '../../components/errors/components.yml#/components/responses/Forbidden' }
    '404':
      description: The entry does not exist, belongs to another user or can no longer be restored (ENTRY_NOT_FOUND).
      content:
        application/problem+json:
          schema: { $ref: '../../components/errors/components.yml#/components/schemas/Problem' }
    '500': { $ref: '../../components/errors/components.yml#/components/responses/InternalServerError' }
```

- `POST …/restore` en lugar de `PATCH` con un campo `deleted`: la edición (`EditEntryRequest`) no ve entradas
  eliminadas y mezclar los dos casos complicaría su validación. Es la ruta que ya fijaba el alcance de la issue.
- `204` repetido al eliminar y `200` repetido al recuperar: la SPA puede reintentar tras un fallo de red sin que el
  segundo intento falle porque el primero sí llegó.

### 2. Borrado lógico con purga de la eliminación anterior

- Columna `deleted_at TIMESTAMPTZ NULL` (migración `V<AAAAMMDDHHmm>__add_entry_deleted_at.sql`, posterior a la última de
  `main`). Eliminar pone `deleted_at = now`; recuperar la vuelve a `NULL`. La fila, sus etiquetas y su clase no se
  tocan, así que recuperar devuelve la entrada intacta y `updatedAt` no cambia.
- Al eliminar una entrada se borran físicamente las demás entradas eliminadas del propietario (`DELETE FROM entry WHERE
  owner_id = ? AND deleted_at IS NOT NULL AND id <> ?`; `entry_tag` cae en cascada). Así «la anterior queda eliminada
  definitivamente» también en el servidor, y como mucho queda una fila eliminada por propietario.
- Alternativas descartadas:
  - *Borrado diferido en la SPA* (no llamar al servidor hasta pasados los 6 s): si se cierra la app antes, la entrada
    no se elimina, y el error «No se ha podido eliminar. La entrada sigue ahí.» llegaría 6 s tarde.
  - *Borrado físico y restauración reenviando la entrada*: el servidor tendría que aceptar un alta con `id`, fechas y
    clase impuestos por el cliente, y las etiquetas o la clase podrían haber cambiado entre medias.
  - *Tabla aparte de entradas eliminadas*: mueve filas y etiquetas en cada borrado y deshacer, y la clave de idempotencia
    del alta dejaría de proteger contra un reintento del alta tras borrar.
  - *Purga programada por antigüedad*: añade un planificador para algo que la regla de la historia ya resuelve.
- **Dominio sin cambios**: una entrada eliminada no se carga nunca como `Entry` (la restricción del §3 la oculta), así
  que el estado no entra en el agregado ni en sus reglas; vive en el puerto de persistencia, como la idempotencia.

### 3. Exclusión global: `@SQLRestriction("deleted_at is null")` en `EntryDb`

- Hibernate añade la condición a toda consulta JPQL, QueryDSL o derivada cuya raíz o unión sea `EntryDb`, incluidas
  subconsultas (`findUsages`). Las lecturas de hoy (clase, resumen, listado de clases, edición, etiquetas) y las de #54,
  #63 y #40 la heredan sin tocarlas.
- Lo que necesita ver filas eliminadas va en SQL nativo en `EntryJpaRepository` (`@Modifying(clearAutomatically =
  true)` en las escrituras):
  - `markDeleted(id, ownerId, now)`: `UPDATE entry SET deleted_at = COALESCE(deleted_at, :now) WHERE id = :id AND
    owner_id = :ownerId` → filas afectadas.
  - `purgeDeletedExcept(ownerId, id)`: la purga del §2.
  - `restore(id, ownerId)`: `UPDATE entry SET deleted_at = NULL WHERE id = :id AND owner_id = :ownerId` → filas.
  - `findByOwnerIdAndIdempotencyKey` pasa a nativa: si un reintento del alta llega después de eliminar la entrada, la
    inserción choca con la clave única y la lectura posterior la tiene que encontrar (si no, `checkNotNull` daría
    `500`). La repetición responde como siempre (`200` con la entrada original); la entrada sigue eliminada.
- Alternativa descartada: añadir `deletedAt.isNull` a mano en cada consulta. Es fácil de olvidar en las consultas que
  llegan con #54, #63, #40 y las métricas; con la restricción, olvidarse es imposible salvo en SQL nativo (riesgo
  abajo).

### 4. Casos de uso (`application`)

- `ports/input/commands/deleteentry/`: `DeleteEntryCommand(entryId: UUID)`, `DeleteEntryUseCase`, `DeleteEntryHandler`
  (`@Transactional`):
  1. `ownerId = currentOwner.get()`; `classSessionRepository.lockOwner(ownerId)` para que dos eliminaciones seguidas
     no se purguen la una a la otra;
  2. `entryRepository.markDeleted(ownerId, id, clock.instant())` o `FunctionalException(ENTRY_NOT_FOUND)`;
  3. `entryRepository.purgeDeletedExcept(ownerId, id)`.
- `ports/input/commands/restoreentry/`: `RestoreEntryCommand(entryId: UUID)`, `RestoreEntryUseCase`,
  `RestoreEntryHandler` (`@Transactional`): `lockOwner`; `entryRepository.restore(ownerId, id)` o `ENTRY_NOT_FOUND`;
  devuelve `taggedEntries.of(ownerId, findForUpdate(ownerId, id))` (ya visible tras el `UPDATE`).
- `EntryRepository` gana `markDeleted(ownerId, id, now): Boolean`, `purgeDeletedExcept(ownerId, id)` y
  `restore(ownerId, id): Boolean`.

### 5. API REST (`api-rest`)

- `EntriesController.deleteEntry(id)` → `DeleteEntryCommand` → `204` (`ResponseEntity.noContent()`).
- `EntriesController.restoreEntry(id)` → `RestoreEntryCommand` → `200` con `EntryRestMapper.toDto(TaggedEntry)`.
- Errores sin código nuevo: `ENTRY_NOT_FOUND`, `VALIDATION_ERROR` y los `401`/`403` de seguridad ya existen.

## Risks / Trade-offs

- [Una consulta en SQL nativo sobre `entry` se salta la restricción] → las de este change son las únicas que deben
  verlas; el `EntryRepositoryIT` comprueba cada lectura con una entrada eliminada, y el proposal avisa a las métricas.
- [Una entrada eliminada sin eliminar después otra se queda en la base de datos] → no se ve ni cuenta en ninguna parte;
  se purga con la siguiente eliminación. Con un solo usuario son como mucho una fila.
- [Recuperar más tarde de 6 s es posible por la API] → la SPA solo lo ofrece en su aviso (y en su «Reintentar» si el
  deshacer falla, que la historia pide); no hay papelera.
- [Reintento del alta de una entrada ya eliminada] → responde la entrada original con `200` y no la resucita; no puede
  pasar desde la SPA salvo con un reintento muy tardío.

## Migration Plan

Columna nueva anulable, sin cambios de datos. Rollback: retirar las operaciones y la restricción, y
`ALTER TABLE entry DROP COLUMN deleted_at` tras purgar las filas con `deleted_at` no nulo.
