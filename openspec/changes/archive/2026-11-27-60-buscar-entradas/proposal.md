## Why

La historia [reinalx/mic-lessoner#58](https://github.com/reinalx/mic-lessoner/issues/58) pide buscar una palabra o
expresión en las entradas para encontrar rápido si ya se cometió un error parecido: en la frase original, la forma
correcta, la explicación, los nombres de sus etiquetas y el nombre de su clase, sin distinguir mayúsculas ni tildes,
tolerando errores de escritura moderados («recieve» encuentra «receive») y resaltando en cada resultado lo que
coincide. Esta subtarea, [reinalx/mic-lessoner#60](https://github.com/reinalx/mic-lessoner/issues/60), añade la
búsqueda al listado `GET /api/entries` y devuelve lo necesario para el subrayado que pinta la `[FE]`
[reinalx/spa-lessoner#19](https://github.com/reinalx/spa-lessoner/issues/19).

Sigue la propuesta funcional acordada (v2, `<!-- functional-brief: 58 -->`) y el diseño aprobado en
[reinalx/mic-lessoner#59](https://github.com/reinalx/mic-lessoner/issues/59) (`<!-- design: 59 -->`, mesas `H58-*`).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en `listEntries`:
  - Parámetro opcional `q` (2 a 100 caracteres tras quitar los espacios de los extremos). Se combina (Y) con
    `pending` (#40) y con los filtros de #57; el orden, la paginación y `totalElements` no cambian de significado:
    `totalElements` cuenta las entradas que cumplen búsqueda y filtros a la vez.
  - `EntryPage` gana `highlights` (solo cuando llega `q`): por cada entrada de `items`, los tramos que coinciden en
    `originalText`, `correctedText`, `explanation` y en el nombre de cada etiqueta, como desplazamientos en el texto
    tal cual se devuelve. Si solo coincide la clase, la entrada lleva sus tramos vacíos.
  - `400 VALIDATION_ERROR` (campo `q`) si `q` tiene menos de 2 o más de 100 caracteres útiles.
- Regla de coincidencia (en `domain` y en PostgreSQL, la misma):
  - Sin distinguir mayúsculas ni tildes.
  - Coincide si el texto contiene la búsqueda tal cual, o si cada palabra de la búsqueda encaja con alguna palabra
    del mismo campo: empieza por ella o, si la palabra buscada tiene 5 letras o más, se diferencia en un error como
    mucho (una letra cambiada, de más o de menos, o dos letras seguidas intercambiadas), o en dos errores si tiene 8
    letras o más.
  - Las palabras de menos de 5 letras no toleran errores: así no traen resultados sin relación.
- Migración Flyway con las extensiones `unaccent` y `fuzzystrmatch` (incluidas en PostgreSQL, sin servicios nuevos)
  y las funciones SQL de la regla.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas`, `77-asignar-clase-entrada` y de
  los changes sin archivar `54-ver-entradas-tabla`, `40-pendientes-completar` y `57-filtrar-entradas`): buscar por
  texto en el listado de entradas y devolver los tramos que coinciden. Solo añade requisitos (`ADDED`).

## Impact

- **API**: `v1/services/entries/entries.yml` (`get` gana `q`); `v1/components/entries/components.yml` gana
  `EntryHighlight`, `TagHighlight` y `TextRange`, y `EntryPage` el campo opcional `highlights`. `Entry` no cambia.
- **Módulos**: `domain` (búsqueda, normalización, tolerancia y tramos), `application` (`EntryFilters.search`,
  `ListedEntry` con sus tramos en `ListEntriesHandler`), `infrastructure/lessoner-postgresql` (migración, condición
  en `listedBy`), `api-rest` (`q` y mapeo de `highlights`) y `boot` (tests de integración).
- **Base de datos**: dos extensiones de confianza (`CREATE EXTENSION` sin superusuario desde PostgreSQL 13) y tres
  funciones; sin cambios de tablas ni índices nuevos.
- **Dependencias entre PRs**: necesita `GET /api/entries` de reinalx/mic-lessoner#54 y `EntryFilters` de
  reinalx/mic-lessoner#40, y toca el mismo `listedBy` y la misma firma de `listEntries` que reinalx/mic-lessoner#57.
  Va apilada sobre la rama de #57 (o sobre la de #40 si #57 aún no ha empezado, rebasando después).
- **SPA**: [reinalx/spa-lessoner#19](https://github.com/reinalx/spa-lessoner/issues/19) consume `q` y `highlights`.

## Fuera de alcance

- Sugerencias o autocompletado (fuera de alcance de la historia).
- Ordenar por relevancia: el orden sigue siendo por fecha, como acordó la historia.
- Buscar en la nota de la clase o en una clase sin título (no tiene nombre que buscar).
- Los filtros (#57), el recuento de pendientes (#40) y el detalle (#63).
- El tramo en el título de la clase: la lista no muestra la clase.
