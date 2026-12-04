## Context

- El color está en el contrato (`TagColor`, `Tag.color` obligatorio), en `domain/tag` (`TagColor`, `Tag`,
  `InitialTagCatalog`), en `TagDb` / `TagMapper` y en la columna `tag.color VARCHAR(20) NOT NULL`
  (`V202610141300__create_tag.sql`).
- Este diseño parte de cómo deja el código la propuesta aprobable de `50-gestionar-etiquetas`, aún sin implementar:
  `Tag.create(ownerId, name, now)` con `SLATE` fijo, la sobrecarga con color para el catálogo, `TagOverview`
  (`allOf` `Tag` + `entryCount`) y la migración `V202612031000__manage_tags.sql`. Si #50 cambia al implementarse,
  hay que revisar esta propuesta.

## Goals / Non-Goals

**Goals:** que no quede ninguna referencia viva al color de las etiquetas.

**Non-Goals:** mantener compatibilidad con clientes que exijan `color`.

## Decisions

### 1. Quitar el campo de golpe, sin periodo de transición

`color` y `TagColor` se eliminan del contrato en el mismo cambio. `TagOverview` y las respuestas de entradas y resumen
lo heredan de `Tag`, así que no hay más schemas que tocar. Alternativa descartada: dejarlo opcional y obsoleto; el
único cliente es la SPA, que ya no lo lee al ejecutar.

### 2. Migración nueva que borra la columna

`V<fecha>__drop_tag_color.sql` con `ALTER TABLE tag DROP COLUMN color;`, con una versión posterior a la última que
haya al implementar (incluida la de #50). `V202610141300__create_tag.sql` no se edita: ya está aplicada y Flyway
comprueba su checksum.

### 3. Una sola factoría de etiquetas

`Tag.create(ownerId, name, now)` pasa a ser la única; se borra la sobrecarga con color. `restore(...)` pierde el
parámetro. `InitialTagCatalog.entries` pasa de `List<Pair<TagName, TagColor>>` a `List<TagName>`.

## Risks / Trade-offs

- [El borrado de la columna no se deshace] → el color no tiene uso; el del catálogo se puede reconstruir por nombre y
  el de las nuevas era siempre `SLATE`.
- [La SPA deja de compilar al sincronizar el contrato] → en ejecución no se rompe, así que el backend puede ir
  primero; la PR lo avisa y la SPA quita `TagColorKey` y el color de sus mocks cuando sincronice.
- [Conflictos con #50] → la issue está *blocked by* #50.

## Migration Plan

La migración se aplica al arrancar la versión nueva. La versión anterior no puede arrancar contra el esquema nuevo:
volver atrás exige una migración que recree la columna.
