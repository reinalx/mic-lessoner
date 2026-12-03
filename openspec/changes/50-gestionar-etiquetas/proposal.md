## Why

La historia [reinalx/mic-lessoner#48](https://github.com/reinalx/mic-lessoner/issues/48) pide crear, renombrar y
eliminar etiquetas para adaptar la clasificación a cómo aprende cada uno. Hoy el backend solo tiene el catálogo
inicial y `GET /api/tags` ([#47](https://github.com/reinalx/mic-lessoner/issues/47)). Esta subtarea,
[reinalx/mic-lessoner#50](https://github.com/reinalx/mic-lessoner/issues/50), añade la gestión siguiendo la
[propuesta funcional acordada](https://github.com/reinalx/mic-lessoner/issues/48#issuecomment-7390294882) (v2) y el diseño
aprobado ([#49](https://github.com/reinalx/mic-lessoner/issues/49), página
[#48 Gestionar mis etiquetas](https://claude.ai/artifact/CVzRGUQR8CjVmzo24NzwjD#page-h48)).

La propuesta acordada sustituye al alcance inicial de la issue en un punto: eliminar **no** desasocia la etiqueta de
sus entradas, es un borrado lógico (la etiqueta se retira, las entradas la conservan).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`
  [reinalx/spa-lessoner#16](https://github.com/reinalx/spa-lessoner/issues/16)):
  - `GET /api/tags` devuelve además `entryCount` en cada etiqueta (esquema nuevo `TagOverview`, ampliación aditiva) y
    ya no incluye las eliminadas.
  - `GET /api/tags/deleted` (`listDeletedTags`): etiquetas eliminadas con su `entryCount`, para avisar al crear de que
    se recuperará una.
  - `POST /api/tags` (`createTag`): crea una etiqueta (`201`) o, si el nombre es el de una eliminada, la recupera
    con sus entradas (`200`).
  - `PATCH /api/tags/{tagId}` (`renameTag`) y `DELETE /api/tags/{tagId}` (`deleteTag`).
  - Errores nuevos `409 TAG_NAME_IN_USE` y `409 TAG_NAME_DELETED`, con `details.tagId` y `details.name`.
- Nombre de etiqueta: recortado, con los espacios interiores repetidos reducidos a uno, de 1 a 30 caracteres (antes
  40) y único por propietario sin distinguir mayúsculas ni tildes («Gramatica» = «Gramática»), contando también las
  eliminadas. La misma comparación decide la recuperación al crear y `TAG_NAME_DELETED` al renombrar. El índice único
  de la tabla `tag` pasa a comparar el nombre plegado.
- Borrado lógico: la etiqueta eliminada deja de listarse, de poder asignarse a una entrada y de contar en los filtros y
  en las etiquetas más repetidas de una clase; las entradas que la tenían la conservan y la siguen devolviendo igual.
  Al editar una entrada se puede mantener o quitar una eliminada que ya tenía, pero no añadirla. El estado
  «pendiente» no cambia.
- Las etiquetas del catálogo inicial se renombran y eliminan igual que las demás.
- Las etiquetas nuevas no eligen color: se guardan con `SLATE` porque el contrato vigente aún exige `color`
  (design.md §2).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tags`: crear, recuperar, renombrar y eliminar etiquetas; listado con `entryCount` y sin eliminadas; listado de
  eliminadas; nombre de hasta 30 caracteres; color fijo para las etiquetas nuevas.
- `entries`: una etiqueta eliminada no se puede asignar al registrar ni añadir al editar, pero la entrada que ya la
  tiene la conserva y la devuelve.
- `class-sessions`: las etiquetas eliminadas no cuentan en `topTags` del resumen de una clase.

## Impact

- `apis/openapi/lessoner/`: `v1/components/tags/components.yml`, `v1/services/tags/` (`tags.yml`, nuevos
  `tags-detail.yml` y `tags-deleted.yml`) y `openapi-rest.yml`. La SPA tiene que sincronizar el contrato
  (`npm run api:sync`); el cambio en `GET /api/tags` es aditivo.
- `domain/tag` (`Tag`, `TagName`), `ErrorCode`, `ClassSessionSummary`.
- `application`: comandos `createtag`, `renametag`, `deletetag`; consultas `listtags` y `listdeletedtags`;
  `TagRepository`, `TaggedEntries`, `EditEntryHandler`.
- `infrastructure/lessoner-postgresql`: migración `tag.deleted_at`, `TagDb`, `TagJpaRepository`,
  `TagPostgresqlAdapter` y el filtro por etiquetas de `EntryPostgresqlAdapter`.
- `api-rest`: `TagsController`, `TagRestMapper`.

## Fuera de alcance

- Fusionar etiquetas (por eso no se permite renombrar al nombre de una eliminada).
- Ver o restaurar la lista de eliminadas en la interfaz: `GET /api/tags/deleted` solo sirve para avisar al crear.
- Ordenar etiquetas a mano, etiquetas anidadas y colores por etiqueta.
- Quitar `color` del modelo y del contrato: queda pendiente para una issue aparte (design.md §2).
