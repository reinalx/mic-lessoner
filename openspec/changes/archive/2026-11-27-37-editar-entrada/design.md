## Context

- Este change se apoya en `28-registro-rapido` (propuesta aprobada como base en
  [#28](https://github.com/reinalx/mic-lessoner/issues/28#issuecomment-6164730194), aún sin implementar), que deja:
  - el contrato `entries`: tag `entries`, `POST /api/entries` en `v1/services/entries/entries.yml` y los esquemas
    `RegisterEntryRequest` y `Entry { id, originalText, correctedText, explanation | null, pending, occurredAt,
    createdAt, updatedAt }` en `v1/components/entries/components.yml`, con `security` `sessionCookie` y `csrfHeader`;
  - el agregado `Entry` (`EntryId`, `EntryText`, `Explanation`), con `isPending = explanation == null` como único sitio
    de la regla, y las fechas truncadas a microsegundos;
  - `EntryRepository` (`insertIfAbsent`, `findByIdempotencyKey`), `EntryDb` con `idempotency_key` y
    `request_fingerprint`, `EntryMapper` y `EntryPostgresqlAdapter`;
  - `EntriesController`, `EntryRestMapper` y la sobrescritura de `handleTypeMismatch` en `GlobalExceptionHandler` para
    las cabeceras que no se pueden convertir.

  Su design.md §6 ya reserva `PATCH /api/entries/{id}` para esta historia, con `updatedAt` que cambia y `occurredAt`
  que no.
- `main` ya tiene `11-acceso-sesion`: `CurrentOwner`, el bean `Clock`, CSRF en `POST`, `PUT`, `PATCH` y `DELETE`, y
  `ErrorCode.RESOURCE_NOT_FOUND(404)` de la plantilla, sin uso.
- El generador `kotlin-spring` 7.1.0 (`interfaceOnly`, `useTags`, sufijo `DTO`) genera los campos opcionales como
  `String? = null`: un campo ausente y uno `null` llegan igual al controlador.
- La persistencia ya bloquea filas con `@Lock(PESSIMISTIC_WRITE)` en una consulta `findForUpdate`
  (`LoginAttemptsJpaRepository`).

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato del `PATCH`, del que depende la `[FE]` reinalx/spa-lessoner#12.
- Una única operación de edición parcial que sirva para la hoja «Editar entrada» y para «Completar pendientes» de #19,
  y que #45 y #75 amplíen añadiendo campos opcionales (§6).
- Reglas (qué cambia, `updatedAt`, «pendiente») en `domain`, probadas sin Spring.

**Non-Goals:**
- `GET /api/entries/{id}`: es de #63. La SPA abre la edición con la entrada que ya tiene en su lista.
- Concurrencia optimista entre dispositivos (`ETag`/`If-Match`).

## Decisions

### 1. Contrato de API (`apis/openapi/lessoner/`)

`PATCH` en `v1/services/entries/entries-detail.yml`, registrado en `openapi-rest.yml` como path `/entries/{id}`. El
esquema y el parámetro van en `v1/components/entries/components.yml`, junto a los de #28.

| Operación | `operationId` | Petición | Respuestas |
|---|---|---|---|
| `PATCH /api/entries/{id}` | `editEntry` | path `id` + `EditEntryRequest` | `200` `Entry` · `400 BadRequest` (`VALIDATION_ERROR`) · `401 Unauthorized` · `403 Forbidden` (`ACCESS_DENIED`) · `404 NotFound` (`ENTRY_NOT_FOUND`) · `500` |

```yaml
parameters:
  EntryId:
    name: id
    in: path
    required: true
    schema: { type: string, format: uuid }
schemas:
  EditEntryRequest:
    type: object
    description: >
      Changes to apply to the entry. A property that is absent or null keeps its current value.
    properties:
      originalText:  { type: string, minLength: 1, maxLength: 500, pattern: '[\s\S]*\S[\s\S]*', example: I have 30 years }
      correctedText: { type: string, minLength: 1, maxLength: 500, pattern: '[\s\S]*\S[\s\S]*', example: I am 30 years old }
      explanation:
        type: string
        nullable: true
        maxLength: 2000
        description: A blank value removes the explanation.
        example: Age goes with the verb to be
```

- `requestBody` obligatorio (`{}` es válido y no cambia nada) y `security` con `sessionCookie` y `csrfHeader`, como
  `registerEntry`.
- Mismas restricciones y mismo patrón que `RegisterEntryRequest`: Bean Validation no comprueba `@Size` ni `@Pattern`
  sobre un `null`, así que un campo ausente pasa y uno presente se valida igual que en el alta.
- La respuesta reutiliza `Entry` sin tocarlo.
- Nuevo `ErrorCode`: `ENTRY_NOT_FOUND(404, "Entry not found")`. Uno propio, y no `RESOURCE_NOT_FOUND`, para que la SPA
  sepa qué no existe cuando una petición mencione otros recursos (la clase de #75). Lo reutilizarán #63 y #43.
- El parámetro `EntryId` y el fichero `entries-detail.yml` los reutilizarán `GET` (#63) y `DELETE` (#43).

**Semántica del parcial.** Ausente o `null` = no cambia; `explanation` en blanco = quitarla. Alternativas descartadas:
- *JSON Merge Patch* (`null` borra): con `kotlin-spring` no se distingue un `null` de un campo ausente sin cambiar el
  generador o deserializar a mano. Además, #28 ya trata la explicación en blanco como ausente, así que «en blanco la
  quita» es coherente.
- *Sustituir todos los campos editables* (estilo `PUT`): rompería al crecer. Cuando #45 añada `tagIds`, un cliente que
  no los envíe borraría las etiquetas; y «Completar pendientes» de #19 tendría que reenviar las frases que no edita.

### 2. Dominio

- `EntryEdit` (en `domain/entry`), los cambios pedidos, ya como value objects:
  - `originalText: EntryText?` y `correctedText: EntryText?`: `null` es «no cambia»;
  - `explanation: ExplanationEdit`: `Keep` o `Replace(Explanation?)`, donde `Replace(null)` quita la explicación. Hace
    falta un tipo propio porque aquí `null` no puede significar a la vez «no cambia» y «quitar».
- `Entry.edit(edit: EntryEdit, now: Instant): Entry`:
  - calcula los valores resultantes; si son iguales a los actuales, devuelve la misma entrada, sin tocar `updatedAt`;
  - si no, devuelve una copia con los valores nuevos y `updatedAt = now` truncado a microsegundos, como en el alta;
  - `id`, `ownerId`, `occurredAt` y `createdAt` no cambian nunca;
  - `isPending` sigue derivado, así que se recalcula solo.

  Que una edición sin cambios no mueva `updatedAt` hace el `PATCH` idempotente: reintentarlo tras perder la respuesta
  devuelve exactamente lo mismo.
- La huella del alta (`registrationFingerprint()`) y la clave de idempotencia no cambian al editar: describen lo que se
  envió al registrar, no el estado actual. Así un `POST` repetido tras editar sigue siendo el mismo envío y devuelve la
  entrada editada (§5 de `28-registro-rapido` ya lo previó al descartar comparar con los campos guardados).

### 3. Caso de uso

- `application/ports/input/commands/editentry`: `EditEntryCommand(entryId: UUID, originalText: String?,
  correctedText: String?, explanation: String?)`, `EditEntryUseCase` y `EditEntryHandler`, que devuelve la `Entry`.
- `EditEntryHandler`, en una transacción:
  1. `ownerId = currentOwner.get()`;
  2. `entry = entryRepository.findForUpdate(ownerId, EntryId(entryId))`, o `FunctionalException(ENTRY_NOT_FOUND)`;
  3. construye el `EntryEdit`: `EntryText(it)` para las frases presentes y, para la explicación, `Keep` si llega
     `null` o `Replace(Explanation.ofNullable(it))` si llega texto;
  4. `edited = entry.edit(edit, clock.instant())`; si `edited` es distinta de `entry`, `entryRepository.update(edited)`;
  5. devuelve `edited`.
- `ports/output/entry/EntryRepository` gana `findForUpdate(ownerId, id): Entry?` y `update(entry)`.
- Por qué bloquear: el `PATCH` es parcial, pero la actualización escribe todos los campos editables a partir de lo leído.
  Sin bloqueo, dos ediciones simultáneas de campos distintos (la hoja en un dispositivo y «Completar pendientes» en
  otro) leerían lo mismo y la segunda desharía la primera. Con `SELECT … FOR UPDATE` la segunda espera y parte del
  resultado de la primera. Es el mismo patrón que `LoginAttemptsJpaRepository.findForUpdate`.

### 4. Persistencia y API

- `EntryJpaRepository.findForUpdate(id, ownerId)`: `@Lock(PESSIMISTIC_WRITE)` y `@Query` por `id` y `ownerId`. El
  filtro por propietario va en la consulta: una entrada de otro propietario no se lee nunca, y por eso da el mismo
  `404` que una que no existe.
- `EntryPostgresqlAdapter.update(entry)`: carga la `EntryDb` (ya está en el contexto de persistencia de la transacción)
  y le copia solo `originalText`, `correctedText`, `explanation` y `updatedAt` con un método `@MappingTarget` de
  `EntryMapper` que ignora el resto. Así nunca se tocan `owner_id`, `occurred_at`, `created_at`, `idempotency_key` ni
  `request_fingerprint`.
- Sin migración: las columnas ya existen y la búsqueda va por la clave primaria.
- `EntriesController.editEntry(id, editEntryRequestDTO)`: `EntryRestMapper` pasa del DTO al comando, y la `Entry` a
  `EntryDTO` como en el alta. Responde `200`.
- `GlobalExceptionHandler`: `handleTypeMismatch` (que #28 ya sobrescribe para las cabeceras) responde también
  `400 VALIDATION_ERROR` cuando lo que no se puede convertir es una variable de la ruta, con `field` igual a su nombre
  (`id`). Si la sobrescritura de #28 ya toma el nombre del parámetro en todos los casos, basta con probarlo.

### 5. Tests

- Dominio: `Entry.edit` con cada campo, varios a la vez, espacios, explicación quitada, sin cambios (misma instancia y
  mismo `updatedAt`) y fechas que no cambian; `isPending` antes y después.
- Caso de uso (MockK + Instancio): entrada de otro propietario o inexistente → `ENTRY_NOT_FOUND` sin `update`; sin
  cambios → sin `update`; con cambios → `update` con la fecha del reloj.
- Persistencia (`EntryRepositoryIT`): `findForUpdate` no devuelve la entrada de otro propietario; `update` cambia solo
  las columnas editables.
- API (`EntriesControllerTest`) y extremo a extremo (`EntriesIT`): cada escenario de `specs/entries/spec.md`, incluidas
  las ediciones simultáneas (dos hilos con campos distintos) y el `POST` repetido tras editar.

### 6. Cómo crece el `PATCH`

| Historia | Dominio | Contrato (sin romper) |
|---|---|---|
| [#45](https://github.com/reinalx/mic-lessoner/issues/45) etiquetas | `EntryEdit.tags: Set<TagId>?` (`null` = no cambia); `isPending` también sin etiquetas | `tagIds` opcional en `EditEntryRequest`: ausente o `null` conserva las etiquetas, `[]` las quita todas y una lista sustituye a las actuales. Validar que son del propietario. `pending` cambia de regla, no de forma |
| [#75](https://github.com/reinalx/mic-lessoner/issues/75) clase | cambiar la clase solo sin clase en curso | Necesita distinguir «no cambia» de «sin clase». Sugerencia compatible con el generador: un objeto opcional `classSession: { id: uuid \| null }` (ausente = no cambia). Lo decide #75 |
| [#29](https://github.com/reinalx/mic-lessoner/issues/29) tipo | si el tipo es editable, `EntryEdit.type: EntryType?` | `type` opcional |
| [#43](https://github.com/reinalx/mic-lessoner/issues/43) borrado | `findForUpdate` excluye las borradas | `404 ENTRY_NOT_FOUND` también para las borradas |
| [#63](https://github.com/reinalx/mic-lessoner/issues/63) detalle | `findById` sin bloqueo | `GET` en `entries-detail.yml` con `EntryId` y el mismo `404` |

Reglas: todo campo nuevo de `EditEntryRequest` es opcional y su ausencia conserva el valor; un campo que se pueda
vaciar necesita una forma explícita de vaciarlo (blanco, lista vacía u objeto) distinta de `null`; los campos de
`Entry` se añaden, nunca se renombran.

## Risks / Trade-offs

- [`null` no borra] Un cliente que espere *JSON Merge Patch* y envíe `"explanation": null` no la quitará. → Lo dice la
  descripción del esquema y lo prueba la `[FE]`, que envía `""` para quitarla.
- [La última edición gana entre dispositivos] Si se edita la misma entrada en dos dispositivos con la hoja abierta, la
  segunda en guardar sobrescribe los campos que envía. → Con un único usuario es aceptable; el bloqueo evita al menos
  que se pierdan los campos que no envía.
- [Bloqueo de fila] Una edición espera a la otra. → Transacciones de milisegundos sobre una fila; sin riesgo de
  interbloqueo, porque cada una bloquea una sola fila.
- [PR apilada] Depende de `28-registro-rapido`, sin implementar todavía. → Rama `feat/37-editar-entrada` sobre
  `feat/28-registro-rapido`; si el contrato de #28 cambia en su revisión, se rebasa y se ajusta.

## Migration Plan

Sin cambios de esquema. Marcha atrás: revertir el despliegue; el endpoint desaparece y los datos editados siguen siendo
válidos para la versión anterior.
