## Context

- Parte de changes aprobados y aún sin mergear, de los que reutiliza contratos y código sin redefinirlos:
  - `28-registro-rapido` ([#28](https://github.com/reinalx/mic-lessoner/issues/28#issuecomment-6164730194)):
    `POST /api/entries` con `Idempotency-Key`, `RegisterEntryRequest`, `Entry`, `RegisterEntryHandler` (`insertIfAbsent`
    + `findByIdempotencyKey`), `registrationFingerprint()` con `RequestFingerprint.of(vararg parts)` y su §6: los campos
    nuevos de la petición son opcionales, su ausencia reproduce el comportamiento anterior y los que elige el cliente
    entran en la huella.
  - `37-editar-entrada` ([#37](https://github.com/reinalx/mic-lessoner/issues/37#issuecomment-6168410620)):
    `PATCH /api/entries/{id}` (`editEntry`) con `EditEntryRequest`, «ausente o `null` = no cambia», `EntryEdit`,
    `Entry.edit(edit, now)` (sin cambios no mueve `updatedAt`), `EditEntryHandler` con `findForUpdate` y `update`, y
    `ENTRY_NOT_FOUND`. Su §6 deja a #75 decidir cómo distinguir «no cambia» de «sin clase», y sugiere
    `classSession: { id | null }`.
  - `15-iniciar-sesion-clase`: `ClassSession`, `ClassSessionRepository` con `lockOwner(ownerId)`, `findActive` y
    `findById(ownerId, id)`, y `409 CLASS_SESSION_ALREADY_ACTIVE` con `details.activeSession`
    (`ClassSessionAlreadyActiveProblem`).
  - `18-entradas-clase-activa` ([#18](https://github.com/reinalx/mic-lessoner/issues/18#issuecomment-6168453449)):
    `Entry.classSessionId`, la columna `entry.class_session_id`, `Entry.register(…, activeSession, now)` y el alta que
    toma `lockOwner` y lee el reloj después. Su design §1 dejó para #77: «`classSessionId` opcional; su ausencia mantiene
    este comportamiento; con clase en curso, rechazar o ignorar una clase distinta».
  - `47-catalogo-etiquetas` (#47): el precedente de un recurso del cuerpo que no existe (`404 TAG_NOT_FOUND`) y de una
    huella que crece sin cambiar las anteriores.
- Decisiones de comportamiento: `<!-- design: 76 -->` en [#76](https://github.com/reinalx/mic-lessoner/issues/76) y el
  comentario del diseño en la historia #75.

## Goals / Non-Goals

**Goals:**
- Un mismo campo, con la misma forma, para elegir la clase en el alta y para cambiarla en la edición.
- Que la regla de la clase en curso se cumpla en el servidor, con el estado real y sin carreras con empezar o finalizar
  una clase.
- No romper a los clientes de #28, #37 y #18: sin `classSession`, todo funciona como antes, huellas incluidas.

**Non-Goals:**
- Campos nuevos en `Entry` o en `ClassSessionEntries` («apuntada después», §6).
- Un listado de clases propio para el selector: es el `GET /api/class-sessions` de #24.

## Decisions

### 1. Contrato: `classSession: { id: uuid | null }` en el alta y en la edición

En `v1/components/entries/components.yml`:

```yaml
ClassSessionAssignment:
  type: object
  required: [id]
  description: >
    Class session chosen for the entry. A null id means no class session. While a class session is in progress,
    entries always belong to it and no entry can change its class session.
  properties:
    id: { type: string, format: uuid, nullable: true }
```

- `RegisterEntryRequest` gana `classSession: { $ref: ClassSessionAssignment }`, opcional. Ausente: el servidor decide
  como en #18 (la clase en curso o ninguna).
- `EditEntryRequest` gana el mismo campo, opcional. Ausente o `null`: la clase no cambia, como el resto de campos de
  #37.
- Respuestas nuevas:

| Operación | Añade |
|---|---|
| `POST /api/entries` | `404 NotFound` (`CLASS_SESSION_NOT_FOUND`) · `409` también con `CLASS_SESSION_ALREADY_ACTIVE` y `details.activeSession` |
| `PATCH /api/entries/{id}` | `404` también con `CLASS_SESSION_NOT_FOUND` · `409` (`CLASS_SESSION_ALREADY_ACTIVE`, `ClassSessionAlreadyActiveProblem`) |

  El `409` del alta ya existía (`IDEMPOTENCY_KEY_REUSED`, sin `details`); su contenido pasa a
  `anyOf: [Problem, ClassSessionAlreadyActiveProblem]`, y la descripción explica qué `code` lleva cada uno. El `404`
  sigue siendo la respuesta común `NotFound`, con un `code` más.
- `Entry` no cambia: ya trae `classSessionId` (#18), y es lo que la SPA usa para saber dónde quedó.

Por qué un objeto y no `classSessionId` anulable: `kotlin-spring` no distingue un campo ausente de uno `null`, y en la
edición hacen falta los dos significados («no cambia» y «sin clase»). Con el objeto, ausente es «no cambia» y
`{ "id": null }` es «sin clase». Se usa la misma forma en el alta para que la SPA envíe lo mismo en los dos casos.
Alternativas descartadas:
- `classSessionId` en el alta y un booleano `removeClassSession` en la edición: dos formas para lo mismo y una
  combinación inválida (`classSessionId` con `removeClassSession: true`).
- *JSON Merge Patch*: descartado ya en #37 por el generador.

Por qué `CLASS_SESSION_ALREADY_ACTIVE` y no un código nuevo: dice exactamente lo que pasa («ya hay una clase en curso»)
y trae la clase en `details.activeSession`, con la forma que la SPA ya trata desde #5. Así la SPA puede fijar el campo
«Clase» en la clase en curso sin otra petición.

Por qué `404 CLASS_SESSION_NOT_FOUND` y no `RESOURCE_NOT_FOUND`: la clase va en el cuerpo, junto a la entrada de la
ruta, y #37 creó `ENTRY_NOT_FOUND` precisamente para que la SPA sepa qué falta. Sigue el precedente de
`TAG_NOT_FOUND` de #47. Una clase de otro propietario da lo mismo que una que no existe.

### 2. Dominio

- `domain/entry/ClassSessionRequest` (sealed): `Unspecified` (sin `classSession`), `NoClass` (`id` `null`) y
  `Of(ClassSessionId)`. Tiene `fingerprintPart(): String?`, `null` para `Unspecified`.
- La regla de la clase en curso, en un solo sitio del dominio:
  - `ClassSessionRequest.ensureAllowedWith(active: ClassSession?)`: con clase en curso, solo `Unspecified` u
    `Of(active.id)`; si no, `FunctionalException(CLASS_SESSION_ALREADY_ACTIVE, details = activeSession)`, con los mismos
    `details` que arma `ClassSession.start` de #15 (se extrae una función común, p. ej.
    `ClassSession.alreadyActiveError()`, para que las tres salidas tengan la misma forma).
  - `Entry.ensureClassChangeAllowed(target: ClassSessionId?, active: ClassSession?)`: si `target` es igual a
    `classSessionId`, no hay cambio y no se comprueba nada; si es distinto y hay clase en curso, el mismo error.
- `Entry.register(ownerId, …, classSession: ClassSession?, requested: ClassSessionRequest, now)`: sustituye al
  parámetro `activeSession` de #18. `classSession` ya es la clase resuelta (§3). `require` que, si viene, sea del mismo
  propietario y que, si no está finalizada, sea la clase en curso (`requested` permitido): un fallo es un error de
  programación, porque el caso de uso ya filtró y validó.
- `registrationFingerprint()` añade como última parte `requested.fingerprintPart()` solo si no es `null`
  (`"classSession:<uuid>"` o `"classSession:none"`). La huella de un alta sin `classSession` es idéntica a la de #28 y
  #18, así que los reintentos de altas anteriores se siguen reconociendo. Si #47 ya añade las etiquetas, el orden de las
  partes es fijo: contenido, etiquetas (si hay), clase (si se indicó).
- `EntryEdit` gana `classSession: ClassSessionChange` = `Keep` | `MoveTo(ClassSessionId?)`. `Entry.edit` compara el
  destino con `classSessionId`: igual, sin cambio; distinto, copia con el destino y `updatedAt = now`. `occurredAt` y
  `createdAt` no cambian nunca (#37).
- `ErrorCode.CLASS_SESSION_NOT_FOUND(404, "Class session not found")`.

### 3. Casos de uso

**Alta** (`RegisterEntryHandler`, en su transacción):

1. `ownerId = currentOwner.get()`.
2. Si `entryRepository.findByIdempotencyKey(ownerId, key)` encuentra una entrada, se resuelve como reintento (misma
   huella → `200`; otra → `IDEMPOTENCY_KEY_REUSED`) **antes** de validar la clase. Así un reintento devuelve la entrada
   original aunque haya empezado una clase entretanto. La huella se calcula con `Entry.fingerprintOf(...)` sobre los
   datos de la petición, sin crear la entrada.
3. `classSessionRepository.lockOwner(ownerId)`; `active = findActive(ownerId)`.
4. `requested.ensureAllowedWith(active)`.
5. Clase de la entrada: `active` si la hay; si no, `findById(ownerId, id)` para `Of(id)` o
   `FunctionalException(CLASS_SESSION_NOT_FOUND)`; `null` para `Unspecified` y `NoClass`.
6. `now = clock.instant()`, después del bloqueo (como #18), `Entry.register(…)` y el resto como en #28
   (`insertIfAbsent`; si otra petición con la misma clave ganó entre el paso 2 y aquí, se compara su huella).

El paso 2 es una lectura más por alta; sin él, el `409` de la regla tapaba el reintento. El paso 6 sigue protegiendo
las peticiones simultáneas con la misma clave, como en #28.

**Edición** (`EditEntryHandler`, de #37), en su transacción:

1. `ownerId = currentOwner.get()`.
2. Si la petición trae `classSession`: `classSessionRepository.lockOwner(ownerId)` **antes** de leer la entrada, en el
   mismo orden que el alta, para no crear interbloqueos. Sin `classSession`, no se toma: las ediciones de texto no se
   serializan con las clases.
3. `entry = findForUpdate(ownerId, id)` o `ENTRY_NOT_FOUND`.
4. Si hay `classSession` y su `id` es distinto de `entry.classSessionId`:
   1. `active = findActive(ownerId)`; `entry.ensureClassChangeAllowed(target, active)` (`409`);
   2. si `target` no es `null`, `findById(ownerId, target)` o `CLASS_SESSION_NOT_FOUND` (`404`).
5. `EntryEdit` con `MoveTo(target)` o `Keep`, `Entry.edit(edit, clock.instant())` y `update` si cambió algo, como en
   #37. Los errores de los pasos 3 y 4 se lanzan antes de escribir nada, así que no se aplica ningún campo a medias.

Orden de errores: `ENTRY_NOT_FOUND`, `CLASS_SESSION_ALREADY_ACTIVE`, `CLASS_SESSION_NOT_FOUND`. Con una clase en curso
se rechaza cualquier cambio, exista o no la clase de destino.

Por qué el bloqueo por propietario en la edición: `StartClassSessionHandler` (#15) lo toma para empezar una clase. Si
la edición no lo tomara, una entrada podría moverse a una clase pasada justo después de que empezara otra, saltándose
la regla. Alternativa descartada: comprobar sin bloqueo; con un solo usuario el choque es casi imposible, pero la regla
la pidió el usuario explícitamente en el servidor y cuesta una línea.

### 4. Persistencia

- Sin migración: `entry.class_session_id` ya existe (#18), con su clave ajena a `class_session`.
- El método `@MappingTarget` de `EntryMapper` que usa `update` en #37 copia también `classSessionId`. Sigue sin tocar
  `owner_id`, `occurred_at`, `created_at`, `idempotency_key` ni `request_fingerprint`.
- El orden de `GET /api/class-sessions/{id}/entries` (#18) no cambia: por `occurredAt`. Una entrada apuntada después
  sale arriba, como pide el diseño.

### 5. API REST

- `EntryRestMapper` pasa `ClassSessionAssignmentDTO?` a `ClassSessionRequest` en el alta (`null` → `Unspecified`;
  `id` `null` → `NoClass`; `id` → `Of`) y a un `ClassSessionId?` envuelto en la edición (ausente → sin cambio).
- `ClassSessionAssignmentDTO` sin `id` (`{}`): el generador marca `id` como requerido; Jackson con el módulo de Kotlin
  falla al crear el DTO y `GlobalExceptionHandler` lo convierte en `400 VALIDATION_ERROR`, como las propiedades que
  faltan en #28. Un `id` que no es UUID, lo mismo. Se prueban los dos.
- `GlobalExceptionHandler` no cambia: `FunctionalException` con `details` ya sale en Problem Details (#11, #15).

### 6. «Apuntada después» lo calcula la SPA

La marca «apuntada después» (la fecha de la entrada es posterior a la hora de fin de su clase) no la calcula el
servidor:

- Es la comparación de dos datos que ya están en el contrato y que no cambian: `occurredAt` de la entrada (lo pone el
  servidor y no se edita) y `endedAt` de la clase (fijo una vez finalizada). No hay regla que pueda desviarse ni datos
  que la SPA no tenga: dentro de una clase, la SPA ya tiene la clase (resumen de #21 o clase en curso de #5).
- La SPA necesita la misma regla antes de guardar, para avisar en el formulario («Se apuntará hoy a las 21:15, después
  de que terminara la clase»), cuando la entrada aún no existe. Calcularla en el servidor no la quitaría de la SPA.
- Es una propiedad de la entrada respecto a una clase, no de la entrada sola: en `Entry` obligaría a que todo endpoint
  que devuelve entradas (alta, edición, listados de #38 y siguientes) consultara la clase, para un dato que solo se
  pinta dentro de la clase.
- Ningún filtro ni métrica del servidor la usa. Si alguno la necesitara, sería un predicado SQL
  (`e.occurred_at > cs.ended_at`), no un dato guardado.

El backend garantiza lo que la regla necesita: una entrada registrada durante una clase nunca tiene `occurredAt`
posterior al fin de esa clase (bloqueo de #18 y #21), así que solo salen marcadas las que se asignaron o movieron
después.

## Risks / Trade-offs

- [El requisito de #18 cambia antes de archivarse] `18-entradas-clase-activa` dice que la petición no puede indicar la
  clase y que se ignora. → Este change lo modifica (`MODIFIED`) y se archiva después de #28, #37 y #18. El escenario de
  #18 «El cliente intenta elegir la clase» cambia de resultado (de `201` en la clase en curso a `409`); su test de
  integración se actualiza en esta PR.
- [Cuatro PRs de base sin mergear] #15, #18, #28 y #37. → Se apila sobre la rama más alta del stack que tenga las
  cuatro (#37 y #18 parten de #28; #18 también de #15). Si alguna ya está en `main`, se parte de ahí.
- [Lectura extra por alta] El paso 2 del alta busca la clave antes de bloquear. → Una consulta por índice único; con un
  solo usuario no se nota.
- [La SPA con la caché desfasada] Si una clase empieza en otro dispositivo mientras se elige una clase pasada, el alta
  responde `409`. → Es lo pedido: la SPA recibe la clase en curso en `details.activeSession` y fija el campo.
- [Entradas anteriores al inicio de su clase] Mover una entrada a una clase que empezó después de su fecha está
  permitido y no se marca (la regla aprobada solo marca las posteriores al fin). Sale al final de la lista, por fecha. →
  Lo decidido en #76 y en la historia; si se quisiera otra marca, se añadiría en la SPA sin cambiar el contrato.
- [Interbloqueo] La edición con `classSession` toma el bloqueo por propietario y después la fila de la entrada; el alta,
  el bloqueo y después inserta; empezar y finalizar, solo el bloqueo. → Mismo orden en todos: sin ciclos.
