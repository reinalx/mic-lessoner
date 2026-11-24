## Why

La historia [reinalx/mic-lessoner#61](https://github.com/reinalx/mic-lessoner/issues/61) pide abrir una entrada y verla
completa: la frase original, la forma correcta, la explicación entera, las etiquetas, el tipo, la fecha y la clase a la
que pertenece, con «Ir a la clase». Hoy el backend solo da entradas dentro de listas (las de una clase, #18, y el
listado de «Registros» que propone #54) y ninguna dice nada de su clase salvo el `classSessionId`. Esta subtarea,
[reinalx/mic-lessoner#63](https://github.com/reinalx/mic-lessoner/issues/63), publica la lectura de una entrada con sus
etiquetas y los datos de su clase, que consume la `[FE]`
[reinalx/spa-lessoner#20](https://github.com/reinalx/spa-lessoner/issues/20).

Sigue la propuesta funcional acordada (v2, `<!-- functional-brief: 61 -->`) y el diseño aprobado en
[reinalx/mic-lessoner#62](https://github.com/reinalx/mic-lessoner/issues/62) (mesas `H61-*`, comentario
`<!-- design: 62 -->`), cuya tarjeta «Clase» muestra el nombre de la clase («Clase del vie 21 nov») o «Sin clase».

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`), en el tag `entries`:
  - `GET /api/entries/{id}` (`getEntry`) en `v1/services/entries/entries-detail.yml`, junto al `PATCH` de #37.
  - Responde `200` con `EntryDetail { entry: Entry, classSession: ClassSession | null }`: la misma `Entry` que
    devuelven el alta, la edición y el listado (con `pending`, `tags` ordenadas por nombre y `classSessionId`) y la
    `ClassSession` que ya usan las clases (`id`, `title`, `note`, `startedAt`, `endedAt`), o `null` si la entrada no
    tiene clase.
  - `404 ENTRY_NOT_FOUND` si la entrada no existe o es de otro propietario (igual en los dos casos);
    `400 VALIDATION_ERROR` con `field` `id` si el identificador no es un UUID; `401` sin sesión.
- Consulta CQRS `GetEntry` sobre las entradas del propietario autenticado, sin bloqueo.
- La edición (`PATCH /api/entries/{id}`, #37) y el resto del contrato no cambian: el detalle edita con esa operación.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries` (de `28-registro-rapido`, `37-editar-entrada`, `47-catalogo-etiquetas` y `77-asignar-clase-entrada`):
  consultar una entrada con su clase. La capacidad llega con changes aún sin archivar; este change solo añade
  requisitos (`ADDED`).

## Impact

- **API**: `v1/services/entries/entries-detail.yml` gana `get` (`getEntry` en `EntriesApi`, reutiliza el parámetro
  `EntryId`); `v1/components/entries/components.yml` gana `EntryDetail`, registrado en `openapi-rest.yml`. `Entry`,
  `ClassSession` y `EditEntryRequest` no cambian.
- **Módulos**: `application` (consulta `getentry`, read model `EntryDetail`, método `findById` en `EntryRepository`;
  reutiliza `TaggedEntries` y `ClassSessionRepository.findById`), `infrastructure/lessoner-postgresql` (consulta por
  `id` y propietario), `api-rest` (`EntriesController.getEntry` y mapeo a `EntryDetailDTO`, reutilizando
  `ClassSessionRestMapper`) y `boot` (tests de integración). Sin cambios en `domain`.
- **Base de datos**: sin cambios (búsqueda por clave primaria).
- **Dependencias entre PRs**: todo lo que reutiliza ya está en `main`; sale de `main` y no depende de #54.
- **SPA**: [reinalx/spa-lessoner#20](https://github.com/reinalx/spa-lessoner/issues/20) consume este contrato tal cual.

## Fuera de alcance

- Editar la entrada desde el detalle: usa `PATCH /api/entries/{id}` de #37 sin cambios.
- El tipo (error o mejora) y cambiarlo: [#29](https://github.com/reinalx/mic-lessoner/issues/29)
  ([#31](https://github.com/reinalx/mic-lessoner/issues/31)) lo añade como un campo más de `Entry` y de
  `EditEntryRequest`; el detalle lo recibe sin tocar este contrato.
- Eliminar y deshacer: [#41](https://github.com/reinalx/mic-lessoner/issues/41)
  ([#43](https://github.com/reinalx/mic-lessoner/issues/43)), que hará que `getEntry` responda `404` también para las
  entradas eliminadas.
- Entrada anterior y siguiente: la SPA las toma del listado visible (#54, con los filtros de #57 y la búsqueda de #60);
  el servidor no da vecinos.
- Cambiar la clase de la entrada ([#75](https://github.com/reinalx/mic-lessoner/issues/75)) y crear etiquetas nuevas
  ([#45](https://github.com/reinalx/mic-lessoner/issues/45)).
