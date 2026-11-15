## Why

La historia [reinalx/mic-lessoner#35](https://github.com/reinalx/mic-lessoner/issues/35) pide completar o corregir una
entrada después de registrarla: añadir con calma la explicación que faltaba o arreglar lo que se apuntó deprisa en
clase. Esta subtarea, [reinalx/mic-lessoner#37](https://github.com/reinalx/mic-lessoner/issues/37), añade al backend
la edición de entradas sobre el agregado y el contrato que crea la `[BE]`
[#28](https://github.com/reinalx/mic-lessoner/issues/28) (change `28-registro-rapido`). La misma operación la usarán
el flujo «Completar pendientes» de [#19](https://github.com/reinalx/mic-lessoner/issues/19) y, con sus campos, las
etiquetas de [#45](https://github.com/reinalx/mic-lessoner/issues/45) y la clase de
[#75](https://github.com/reinalx/mic-lessoner/issues/75), así que tiene que poder ampliarse sin romper a la SPA.

Criterio matizado en la historia (decisión de la épica [#12](https://github.com/reinalx/mic-lessoner/issues/12)): se
modifican las frases, la explicación y las etiquetas; la fecha es la de cuando se apuntó y no se edita.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea la `[FE]`
  [reinalx/spa-lessoner#12](https://github.com/reinalx/spa-lessoner/issues/12)):
  - `PATCH /api/entries/{id}` (`editEntry`) con `EditEntryRequest { originalText?, correctedText?, explanation? }`.
    Solo cambia lo que se envía: un campo ausente (o `null`) conserva su valor, y una `explanation` en blanco quita la
    explicación.
  - `200` con la `Entry` de #28, tal como queda.
  - `400 VALIDATION_ERROR` por campo (mismos límites que el alta) o si el `id` no es un UUID; `404 ENTRY_NOT_FOUND` si
    la entrada no existe o es de otro propietario; `401` y `403` como el resto de la API.
- Dominio: `Entry.edit(...)` aplica los cambios, recalcula «pendiente» (se deriva, como en #28) y pone `updatedAt` al
  momento de la edición solo si algo cambia. `occurredAt` y `createdAt` no cambian nunca.
- Caso de uso `EditEntry` (CQRS), siempre sobre las entradas del propietario autenticado (`CurrentOwner`), con la
  entrada bloqueada mientras se edita para que dos ediciones parciales simultáneas no se pisen.
- Persistencia: lectura con bloqueo y actualización de las columnas editables de `entry`. No hace falta migración.
- Nuevo `ErrorCode`: `ENTRY_NOT_FOUND(404)`, que reutilizarán el detalle
  ([#63](https://github.com/reinalx/mic-lessoner/issues/63)) y el borrado
  ([#43](https://github.com/reinalx/mic-lessoner/issues/43)).

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries`: edición de una entrada (cambios parciales, fecha fija, «pendiente» recalculado, fecha de la última
  modificación y entradas de otro propietario). La capacidad la crea `28-registro-rapido`, todavía sin archivar; este
  change solo añade requisitos y no cambia los del alta.

## Impact

- **API**: `apis/openapi/lessoner/` gana el path `/entries/{id}` en `v1/services/entries/entries-detail.yml` (donde
  #63 añadirá `GET` y #43 `DELETE`), el esquema `EditEntryRequest` y el parámetro `EntryId` en
  `v1/components/entries/components.yml`. `EntriesApi` gana `editEntry`.
- **Módulos**: `domain` (`Entry.edit`, `EntryEdit`, `ENTRY_NOT_FOUND`), `application` (`commands/editentry` y dos
  métodos nuevos en `EntryRepository`), `infrastructure/lessoner-postgresql` (adaptador, repositorio y mapper de
  `entry`), `api-rest` (`EntriesController`, `EntryRestMapper` y `GlobalExceptionHandler`) y `boot` (tests de
  integración).
- **Base de datos**: sin cambios de esquema.
- **Dependencias entre PRs**: necesita `Entry`, `EntryRepository`, `EntriesController` y el contrato `entries` de
  `28-registro-rapido`, así que su PR va apilada sobre `feat/28-registro-rapido`.
- **SPA**: la `[FE]` [reinalx/spa-lessoner#12](https://github.com/reinalx/spa-lessoner/issues/12) consume este contrato
  tal cual.

## Fuera de alcance

- Etiquetas: el campo `tagIds` y la regla «pendiente sin etiquetas» llegan con
  [#45](https://github.com/reinalx/mic-lessoner/issues/45) ([#47](https://github.com/reinalx/mic-lessoner/issues/47)).
  Este change deja el `PATCH` preparado para recibirlas sin romper nada (design.md §6).
- Cambiar la clase de una entrada, solo sin clase en curso: [#75](https://github.com/reinalx/mic-lessoner/issues/75)
  ([#77](https://github.com/reinalx/mic-lessoner/issues/77)).
- Cambiar el tipo (error o mejora): [#29](https://github.com/reinalx/mic-lessoner/issues/29), si decide que es editable.
- Editar la fecha: no se edita nunca (decisión de #12).
- Consultar una entrada (`GET /api/entries/{id}`): [#63](https://github.com/reinalx/mic-lessoner/issues/63). La SPA
  edita las entradas que ya tiene en sus listas y el `PATCH` devuelve la entrada actualizada.
- Eliminar: [#41](https://github.com/reinalx/mic-lessoner/issues/41). Cuando exista el borrado, editar una entrada
  borrada responderá `404` (lo añade #43).
- Control de concurrencia optimista (`If-Match`/versiones) entre dispositivos: con un único usuario, la última edición
  gana.
