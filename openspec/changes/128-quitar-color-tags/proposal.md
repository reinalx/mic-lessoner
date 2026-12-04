## Why

Las etiquetas ya no tienen color: el diseño ([#127](https://github.com/reinalx/mic-lessoner/issues/127)) las muestra
neutras y la SPA dejó de usarlo ([spa-lessoner#68](https://github.com/reinalx/spa-lessoner/issues/68), decisión de
OpenLore `8755a518`). El backend lo sigue guardando y exigiendo, e incluso inventa uno (`SLATE`) para las etiquetas
nuevas. Issue [reinalx/mic-lessoner#128](https://github.com/reinalx/mic-lessoner/issues/128), subtarea de la historia
[#48](https://github.com/reinalx/mic-lessoner/issues/48). Se aplica después de `50-gestionar-etiquetas`
([#50](https://github.com/reinalx/mic-lessoner/issues/50)).

## What Changes

- **BREAKING**: `Tag` pierde el campo `color` y desaparece el schema `TagColor`. Afecta a toda respuesta con
  etiquetas: gestión y listados de etiquetas, `tags` de las entradas y `topTags` del resumen de clase.
- El dominio deja de tener `TagColor`; el catálogo inicial queda como una lista de nombres.
- Migración Flyway que elimina la columna `tag.color`. Los valores guardados se pierden.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tags`: desaparece «Color de cada etiqueta» y `color` en las respuestas de crear, recuperar, renombrar y listar.
- `entries`: las etiquetas de una entrada se devuelven solo con `id` y `name`.
- `class-sessions`: cada etiqueta de `topTags` se devuelve solo con `id` y `name`.

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` y `v1/components/tags/components.yml`.
- `domain/tag` (`TagColor`, `Tag`, `InitialTagCatalog`), `infrastructure/lessoner-postgresql` (`TagDb`, `TagMapper`,
  migración nueva) y los tests de todos los módulos que construyen etiquetas.
- `spa-lessoner`: al sincronizar el contrato dejan de compilar `TagColorKey`
  (`src/features/tags/model/tag.ts`) y los mocks (`src/features/tags/testing/tagsHandlers.ts`).

## Fuera de alcance

- Cualquier cambio en `spa-lessoner`: sincronizar su contrato y archivar `68-rasgos-plantilla`.
- Cambiar nombres, orden o gestión de etiquetas.
