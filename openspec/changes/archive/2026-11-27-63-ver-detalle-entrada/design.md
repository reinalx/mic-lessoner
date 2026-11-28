## Context

- `main` ya tiene: el esquema `Entry` y `EntryRestMapper.toDto(TaggedEntry)`; `TaggedEntries.of(ownerId, entry)` (las
  etiquetas de una entrada, ordenadas por nombre, con una sola lectura); `EntryRepository.findForUpdate` (con
  bloqueo, para la edición de #37); `ClassSessionRepository.findById(ownerId, id)`; el esquema `ClassSession` y
  `ClassSessionRestMapper.toDto(ClassSession)`; `ErrorCode.ENTRY_NOT_FOUND(404)`; el fichero
  `v1/services/entries/entries-detail.yml` con el `PATCH` (`editEntry`) y el parámetro `EntryId`; y
  `GlobalExceptionHandler.handleTypeMismatch`, que ya responde `400 VALIDATION_ERROR` con el nombre de la variable de
  ruta (`id`) cuando no se puede convertir.
- `entry.class_session_id` tiene clave ajena a `class_session`, y las clases no se borran: si una entrada tiene
  `classSessionId`, su clase existe y es del mismo propietario.
- `EntryDb.tagIds` es un `@ElementCollection(fetch = EAGER)`: leer una sola entrada trae sus etiquetas sin problema
  de N+1.
- La SPA (reinalx/spa-lessoner#20) abre el detalle desde el listado de #54 y necesita, además de la entrada, el nombre
  de su clase para la tarjeta «Clase» (`H61-Detalle-movil`, `H61-Panel-escritorio`). Sin título, la SPA pinta el nombre
  por defecto («Clase del vie 21 nov») a partir de `startedAt`, como en #22.

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato, del que depende reinalx/spa-lessoner#20.
- Una sola petición para pintar el detalle completo, incluida la tarjeta «Clase».
- No duplicar esquemas: reutilizar `Entry` y `ClassSession` tal cual, para que lo que añadan #31 (tipo) y #43
  (borrado) a `Entry` llegue al detalle sin tocar este contrato.

**Non-Goals:**
- Entradas vecinas (anterior y siguiente): las decide la SPA con el listado visible.
- Tipo, borrado, cambio de clase y etiquetas nuevas (ver proposal.md, Fuera de alcance).

## Decisions

### 1. Contrato de API

`get` en `v1/services/entries/entries-detail.yml`, tag `entries`; `EntryDetail` en `v1/components/entries/components.yml`
y registrado en `openapi-rest.yml`.

| Operación | `operationId` | Parámetros | Respuestas |
|---|---|---|---|
| `GET /api/entries/{id}` | `getEntry` | path `id` (`EntryId`, `uuid`) | `200` `EntryDetail` · `400` (`VALIDATION_ERROR`) · `401` · `404` (`ENTRY_NOT_FOUND`) · `500` |

```yaml
get:
  tags: [entries]
  operationId: getEntry
  summary: Get an entry
  description: >
    An entry of the authenticated owner with its tags and the class session it belongs to, if any.
  parameters:
    - $ref: '../../components/entries/components.yml#/components/parameters/EntryId'
  responses:
    '200':
      description: The entry
      content:
        application/json:
          schema: { $ref: '../../components/entries/components.yml#/components/schemas/EntryDetail' }
    '400': { $ref: '../../components/errors/components.yml#/components/responses/BadRequest' }
    '401': { $ref: '../../components/errors/components.yml#/components/responses/Unauthorized' }
    '404':
      description: The entry does not exist or does not belong to the authenticated user (ENTRY_NOT_FOUND)
      content:
        application/problem+json:
          schema: { $ref: '../../components/errors/components.yml#/components/schemas/Problem' }
    '500': { $ref: '../../components/errors/components.yml#/components/responses/InternalServerError' }
```

```yaml
EntryDetail:
  type: object
  description: An entry with the class session it belongs to
  required: [entry, classSession]
  properties:
    entry:
      $ref: '#/components/schemas/Entry'
    classSession:
      description: Class session of the entry (the one in entry.classSessionId), or null when it has none
      nullable: true
      allOf:
        - $ref: '../class-sessions/components.yml#/components/schemas/ClassSession'
```

- Sin `security` propio: usa el `sessionCookie` global, sin `csrfHeader`, como todas las lecturas.
- **Entrada envuelta (`entry` + `classSession`) en lugar de ampliar `Entry`**: añadir la clase a `Entry` la haría
  viajar en el listado, el alta y la edición, que no la necesitan; y copiar los campos de `Entry` en un esquema nuevo
  obligaría a #31 y #43 a tocar los dos. Envuelta, la SPA usa `detail.entry` con los mismos tipos y utilidades que en
  el listado.
- **`ClassSession` completa en lugar de solo `{ id, title }`**: la SPA ya sabe pintar el nombre por defecto a partir
  de `startedAt` y decidir adónde lleva «Ir a la clase» según `endedAt` (clase en curso o pasada). Reutilizar el
  esquema evita otro tipo y otro mapeo.
- `nullable` con `allOf` es la forma de OpenAPI 3.0 de una referencia que puede ser `null`. Se comprueba que
  `kotlin-spring` genera `classSession: ClassSessionDTO?` y que `openapi-typescript` da `ClassSession | null`
  (tasks 1.1). Si el generador de Kotlin no lo admitiera, la alternativa es la misma forma que `ClassSessionAssignment`
  (un objeto siempre presente con campos que pueden ser `null`), que se documentaría en la PR antes de seguir.
- `404` con `ENTRY_NOT_FOUND` (ya existente, #37), descrito en línea como en `editEntry`, para que la SPA sepa que lo
  que falta es la entrada.

### 2. Caso de uso (`application`)

- `ports/input/queries/getentry/`: `GetEntryQuery(entryId: UUID)`, `GetEntryUseCase` y `GetEntryHandler`,
  `@Transactional(readOnly = true)`:
  1. `ownerId = currentOwner.get()`;
  2. `entry = entryRepository.findById(ownerId, EntryId(query.entryId))` o
     `FunctionalException(ENTRY_NOT_FOUND)`;
  3. `classSession = entry.classSessionId?.let { classSessionRepository.findById(ownerId, it) }`;
  4. devuelve `EntryDetail(taggedEntries.of(ownerId, entry), classSession)`.
- Read model `readmodels/entry/EntryDetail(tagged: TaggedEntry, classSession: ClassSession?)`.
- `EntryRepository.findById(ownerId, id): Entry?`, sin bloqueo (la edición sigue usando `findForUpdate`).
- Si `classSessionId` apunta a una clase que no se encuentra (no puede pasar por la clave ajena y porque las clases no
  se borran), la respuesta trae `classSession` `null`; no se inventa un error para un caso imposible.

### 3. Persistencia (`infrastructure/lessoner-postgresql`)

- `EntryJpaRepository.findByIdAndOwnerId(id, ownerId): EntryDb?` (consulta derivada). El filtro por propietario va en
  la consulta: una entrada de otro propietario no se lee nunca, y por eso da el mismo `404` que una que no existe.
- `EntryPostgresqlAdapter.findById` la mapea con `EntryMapper`, como `findForUpdate`.
- Sin migración: la búsqueda va por la clave primaria.
- Cuando #43 añada el borrado, `findById` excluirá las entradas borradas igual que `findForUpdate` (lo anota #43).

### 4. API REST (`api-rest`)

- `EntriesController.getEntry(id)`: `GetEntryQuery(id)` → caso de uso → `EntryDetailDTO`.
- `EntryRestMapper.toDto(detail: EntryDetail): EntryDetailDTO` con `entry` de `toDto(TaggedEntry)` y `classSession`
  de `ClassSessionRestMapper.toDto(ClassSession)` (añadido a `uses`).
- Errores sin código nuevo: `ENTRY_NOT_FOUND` lo traduce `GlobalExceptionHandler` como las demás `FunctionalException`
  y el `id` que no es UUID lo cubre `handleTypeMismatch`.

### 5. Tests

- Caso de uso (MockK + Instancio): entrada con clase → busca la clase del propietario; sin clase → no la busca y
  devuelve `null`; entrada inexistente → `ENTRY_NOT_FOUND` sin leer clases ni etiquetas; usa el propietario de
  `CurrentOwner`.
- Persistencia (`EntryRepositoryIT`): `findById` devuelve la entrada con sus etiquetas y no devuelve la de otro
  propietario.
- API (`EntriesControllerTest`): `200` con `entry` y `classSession` (y con `classSession` `null`), `404`
  `ENTRY_NOT_FOUND` y `400` con `field` `id`.
- Extremo a extremo (`EntryDetailIT`): los escenarios de `specs/entries/spec.md`.

## Risks / Trade-offs

- [El generador no trata bien `nullable` + `allOf`] → se comprueba en la primera tarea, antes de publicar el contrato;
  alternativa en §1.
- [`EntryDetail` y `Entry` divergen si alguien añade campos a uno solo] → `EntryDetail` no repite campos: envuelve
  `Entry`, así que no puede divergir.
- [Dos lecturas más una de etiquetas por consulta] → tres sentencias por clave primaria; despreciable para un detalle.

## Migration Plan

Sin cambios de esquema. Marcha atrás: retirar la operación (la SPA de reinalx/spa-lessoner#20 depende de ella).
