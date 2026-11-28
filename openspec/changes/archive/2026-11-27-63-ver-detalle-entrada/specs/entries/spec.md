## ADDED Requirements

### Requirement: Consultar una entrada
El sistema SHALL devolver en `GET /api/entries/{id}`, con una sesión válida, la entrada del propietario autenticado con
`200` y el cuerpo `{ entry, classSession }`. `entry` SHALL tener la misma forma y los mismos valores que la entrada que
devuelven el registro, la edición y el listado: `id`, `originalText`, `correctedText`, `explanation` (`null` si no
tiene), `pending`, `tags` (ordenadas por nombre), `classSessionId`, `occurredAt`, `createdAt` y `updatedAt`. La
explicación SHALL llegar completa, sin recortar. La consulta MUST NOT cambiar la entrada.

#### Scenario: Entrada completa
- **WHEN** el propietario pide una entrada con explicación y las etiquetas «Tiempos verbales» y «Gramática»
- **THEN** la respuesta es `200` con esa `entry`, `pending` `false` y `tags` en el orden «Gramática», «Tiempos
  verbales»

#### Scenario: Igual que tras editarla
- **WHEN** se edita una entrada con `PATCH /api/entries/{id}` y después se pide `GET /api/entries/{id}`
- **THEN** `entry` coincide campo a campo con la respuesta de la edición

#### Scenario: Entrada pendiente
- **WHEN** la entrada no tiene explicación o no tiene etiquetas
- **THEN** `entry` trae `pending` `true`, con `explanation` `null` o `tags` vacía

#### Scenario: Explicación larga
- **WHEN** la explicación de la entrada tiene 2000 caracteres
- **THEN** `entry.explanation` trae los 2000 caracteres

### Requirement: La clase de la entrada
Si la entrada pertenece a una clase, `classSession` SHALL traer esa clase con la misma forma que en el resto de la API
de clases: `id`, `title` (`null` si la clase no tiene título), `note`, `startedAt` y `endedAt` (`null` mientras está en
curso), y su `id` SHALL ser el `classSessionId` de la entrada. Si la entrada no tiene clase, `classSession` SHALL ser
`null`.

#### Scenario: Entrada de una clase finalizada
- **WHEN** la entrada se registró en una clase sin título que empezó el viernes 21 de noviembre y ya terminó
- **THEN** `classSession` trae esa clase con `title` `null`, su `startedAt` y su `endedAt`

#### Scenario: Entrada de la clase en curso
- **WHEN** la entrada pertenece a la clase en curso
- **THEN** `classSession` trae esa clase con `endedAt` `null`

#### Scenario: Entrada sin clase
- **WHEN** la entrada no pertenece a ninguna clase
- **THEN** `entry.classSessionId` y `classSession` son `null`

#### Scenario: La clase cambia después
- **WHEN** se cambia el título de la clase de una entrada y después se pide la entrada
- **THEN** `classSession.title` es el título nuevo

### Requirement: Solo las entradas del propietario al consultarlas
El sistema SHALL devolver solo entradas del propietario de la sesión. Si la entrada no existe o es de otro propietario,
SHALL responder `404` en Problem Details con `code` `ENTRY_NOT_FOUND`, igual en los dos casos. Si el `id` no es un UUID,
SHALL responder `400` con `code` `VALIDATION_ERROR` y un error con `field` `id`. Sin sesión válida, SHALL responder
`401` (`UNAUTHENTICATED` o `SESSION_EXPIRED`).

#### Scenario: Entrada de otro propietario
- **WHEN** se pide `GET /api/entries/{id}` con el `id` de una entrada de otro propietario
- **THEN** la respuesta es `404` con `code` `ENTRY_NOT_FOUND` y no trae ningún dato de esa entrada

#### Scenario: Entrada que no existe
- **WHEN** se pide `GET /api/entries/{id}` con un UUID que no es de ninguna entrada
- **THEN** la respuesta es `404` con `code` `ENTRY_NOT_FOUND`

#### Scenario: Identificador que no es un UUID
- **WHEN** se pide `GET /api/entries/abc`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `id`

#### Scenario: Sin sesión
- **WHEN** se pide `GET /api/entries/{id}` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`
