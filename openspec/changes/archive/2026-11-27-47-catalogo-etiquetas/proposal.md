## Why

La historia [reinalx/mic-lessoner#45](https://github.com/reinalx/mic-lessoner/issues/45) pide clasificar las entradas
con etiquetas desde el primer uso, sin tener que crearlas: un catálogo inicial de 12 tipos de error, asignar una o
varias al registrar y al editar, que una entrada sin etiquetas quede pendiente, que las más usadas salgan primero y
que cada una tenga su color. Esta subtarea, [reinalx/mic-lessoner#47](https://github.com/reinalx/mic-lessoner/issues/47),
lo implementa en el backend. Amplía el alta y la edición de entradas tal como lo previeron sus changes, sin redefinir
sus contratos:

- `28-registro-rapido` ([#28](https://github.com/reinalx/mic-lessoner/issues/28)), design.md §6: `tagIds` opcional en
  la petición, `tags` en `Entry`, y `pending` cambia de regla, no de forma.
- `37-editar-entrada` ([#37](https://github.com/reinalx/mic-lessoner/issues/37)), design.md §6: `tagIds` opcional en
  `EditEntryRequest`; ausente o `null` conserva, `[]` quita y una lista sustituye.

El diseño de la historia ([reinalx/mic-lessoner#46](https://github.com/reinalx/mic-lessoner/issues/46)) aún no está
hecho. Los colores salen del sistema visual base ([#7](https://github.com/reinalx/mic-lessoner/issues/7),
[Lessoner · Sistema visual](https://claude.ai/artifact/CVzRGUQR8CjVmzo24NzwjD), «Fundamentos»), que ya asigna sus 8
pares de color a 8 de las etiquetas del catálogo. Las otras 4 llevan 4 colores nuevos y provisionales hasta #46
(design.md §2).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`
  [reinalx/spa-lessoner#15](https://github.com/reinalx/spa-lessoner/issues/15)):
  - recurso nuevo `tags`: `GET /api/tags` (`listTags`) responde `200` con las etiquetas del propietario
    (`Tag { id, name, color }`), las más usadas primero, y `401` sin sesión;
  - `color` es una clave de una paleta cerrada de 12 colores (`TagColor`), no un valor hexadecimal: la SPA la
    traduce a su par fondo/texto;
  - `RegisterEntryRequest` y `EditEntryRequest` ganan `tagIds` opcional (lista de UUID sin repetidos);
  - `Entry` gana `tags` (obligatorio; lista vacía si no tiene), con `id`, `name` y `color` de cada etiqueta, en
    todas las respuestas que devuelven entradas;
  - `404 TAG_NOT_FOUND` (nuevo), con `details.tagIds`, si alguna etiqueta no existe o es de otro propietario.
- Agregado `Tag` en el dominio (propietario, nombre, color y fecha de creación) y la paleta `TagColor`.
- Catálogo inicial: Gramática, Tiempos verbales, Preposiciones, Artículos, Orden de palabras, Vocabulario, Traducción
  literal, False friends, Collocations, Phrasal verbs, Pronunciación y Ortografía, cada una con un color distinto. Se
  crea una sola vez por propietario, al arrancar la aplicación para el propietario configurado, y nunca se vuelve a
  crear.
- Orden por uso: número de entradas del propietario con esa etiqueta, de más a menos; a igualdad, por nombre.
- Entradas: asignar etiquetas al registrar y al editar, y la regla «pendiente de completar» pasa a ser «sin
  explicación **o** sin etiquetas». La huella de idempotencia del alta incluye las etiquetas elegidas.
- Migración Flyway: tablas `tag`, `entry_tag` y `tag_catalog_seed`.

## Capabilities

### New Capabilities
- `tags`: catálogo inicial de etiquetas por propietario, sus colores y su listado ordenado por uso.

### Modified Capabilities
- `entries`: etiquetas al registrar y al editar, etiquetas en la respuesta, reintentos con etiquetas y la regla de
  «pendiente». La capacidad la crean `28-registro-rapido` y `37-editar-entrada`, aún sin archivar: este change
  modifica sus requisitos «Pendiente de completar» y «Pendiente recalculado al editar», así que se archiva después que
  ellos.

## Impact

- **API**: `apis/openapi/lessoner/` gana el tag `tags` (genera `TagsApi`), el path `/tags`, los esquemas `Tag`,
  `TagColor` y `TagNotFoundProblem` en `v1/components/tags/components.yml`, y los campos `tagIds` y `tags` en los
  esquemas de `v1/components/entries/components.yml`. Todo es aditivo para la SPA.
- **Módulos**: `domain` (`tag`, `Entry`, `EntryEdit`, `ErrorCode`), `application` (`commands/seedtagcatalog`,
  `queries/listtags`, los handlers de alta y edición, `ports/output/tag` y un modelo de lectura de entrada con sus
  etiquetas), `infrastructure/lessoner-postgresql` (`TagDb`, `EntryDb.tagIds`, adaptadores y migración), `api-rest`
  (`TagsController`, `EntriesController` y sus mappers) y `boot` (arranque del catálogo y tests de integración).
- **Base de datos**: tablas nuevas `tag`, `entry_tag` y `tag_catalog_seed`; `entry` no cambia.
- **Dependencias entre PRs**: necesita `Entry`, `EntryEdit`, `EntryRepository`, `EntriesController` y el contrato
  `entries` de `28-registro-rapido` y `37-editar-entrada`, aún sin implementar. Va apilada sobre
  `feat/37-editar-entrada`. Si la lista de entradas de una clase de
  [#18](https://github.com/reinalx/mic-lessoner/issues/18) (`18-entradas-clase-activa`) ya existe al implementarlo, sus
  entradas también llevan `tags` (design.md §5).
- **SPA**: la `[FE]` [reinalx/spa-lessoner#15](https://github.com/reinalx/spa-lessoner/issues/15) consume este contrato
  tal cual.

## Fuera de alcance

- Crear, renombrar, eliminar o recolorear etiquetas, y la unicidad del nombre sin distinguir mayúsculas como regla de
  la API: [#48](https://github.com/reinalx/mic-lessoner/issues/48) ([#50](https://github.com/reinalx/mic-lessoner/issues/50)).
  Este change deja la paleta, el índice de unicidad y el recuento de uso que necesitará (design.md §7).
- Las «Etiquetas más repetidas» del resumen de una clase: [#19](https://github.com/reinalx/mic-lessoner/issues/19)
  ([#21](https://github.com/reinalx/mic-lessoner/issues/21)), sobre las etiquetas de las entradas que deja este change.
- Filtrar entradas por etiqueta ([#55](https://github.com/reinalx/mic-lessoner/issues/55)) y las métricas por
  etiqueta.
- Los valores hexadecimales de los colores y la paleta definitiva: son de la SPA y del diseño de
  [#46](https://github.com/reinalx/mic-lessoner/issues/46). El backend solo guarda la clave.
