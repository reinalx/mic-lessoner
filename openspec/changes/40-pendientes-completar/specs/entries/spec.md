## ADDED Requirements

### Requirement: Criterio de entrada pendiente
Una entrada SHALL estar pendiente si le falta la explicación o no tiene ninguna etiqueta, sea cual sea su clase (o
ninguna) y su tipo. El mismo criterio MUST decidir el campo `pending` de cada `Entry`, el filtro `pending` del
listado y el recuento de pendientes, de modo que nunca discrepen. Una entrada solo MUST dejar de estar pendiente
cuando tiene explicación y al menos una etiqueta; no hay otra forma de sacarla.

#### Scenario: Sin explicación
- **WHEN** una entrada tiene etiquetas y no tiene explicación
- **THEN** su `pending` es `true`, aparece con `pending=true` y cuenta en el recuento

#### Scenario: Sin etiquetas
- **WHEN** una entrada tiene explicación y no tiene etiquetas
- **THEN** su `pending` es `true`, aparece con `pending=true` y cuenta en el recuento

#### Scenario: Completa
- **WHEN** una entrada tiene explicación y al menos una etiqueta
- **THEN** su `pending` es `false`, no aparece con `pending=true`, aparece con `pending=false` y no cuenta en el
  recuento

#### Scenario: Completada al editarla
- **WHEN** una entrada pendiente se edita con `PATCH /api/entries/{id}` y queda con explicación y etiquetas
- **THEN** la siguiente petición con `pending=true` ya no la trae y el recuento es uno menos

#### Scenario: Vuelve a estar pendiente
- **WHEN** a una entrada completa se le quitan todas las etiquetas con `PATCH /api/entries/{id}`
- **THEN** vuelve a aparecer con `pending=true` y el recuento es uno más

### Requirement: Filtrar el listado por pendientes
`GET /api/entries` SHALL aceptar el parámetro opcional `pending`: con `true` devuelve solo las entradas pendientes
del propietario autenticado; con `false`, solo las completas; sin él, todas. El orden, la paginación y la forma de la
respuesta MUST ser los del listado sin filtro, y `totalElements` y `totalPages` MUST contar solo las entradas que
cumplen el filtro. Un valor que no sea booleano MUST responder `400` con `code` `VALIDATION_ERROR` en Problem Details.

#### Scenario: Solo pendientes
- **WHEN** el propietario tiene 3 entradas pendientes y 2 completas y pide `GET /api/entries?pending=true`
- **THEN** recibe `200` con las 3 pendientes, todas con `pending` `true`, y `totalElements` `3`

#### Scenario: Mismo orden que el listado
- **WHEN** hay pendientes del 8 y del 13 de octubre y se pide `pending=true`
- **THEN** la del 13 de octubre va primero, y a igual `occurredAt` el orden sigue `createdAt` e `id` descendentes

#### Scenario: Pendientes por páginas
- **WHEN** hay 45 pendientes y se piden las páginas 0, 1 y 2 con `size=20` y `pending=true`
- **THEN** entre las tres traen las 45 sin repetir ninguna, con `totalElements` `45` y `totalPages` `3`

#### Scenario: Pendientes de cualquier clase
- **WHEN** hay entradas pendientes de una clase terminada, de la clase en curso y sin clase
- **THEN** `pending=true` las trae todas

#### Scenario: Sin pendientes
- **WHEN** todas las entradas del propietario están completas y pide `pending=true`
- **THEN** recibe `200` con `items` vacío, `totalElements` `0` y `totalPages` `0`

#### Scenario: Pendientes de otro propietario
- **WHEN** otro propietario tiene entradas pendientes
- **THEN** no aparecen en el listado ni cuentan en `totalElements`

#### Scenario: Sin el parámetro
- **WHEN** se pide `GET /api/entries` sin `pending`
- **THEN** la respuesta es la del listado de todas las entradas

#### Scenario: Valor no válido
- **WHEN** se pide `GET /api/entries?pending=quizas`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR`

### Requirement: Recuento de entradas pendientes
`GET /api/entries/pending/count` SHALL responder `200` con `{ "count": N }`, donde `N` es el número de entradas
pendientes del propietario autenticado, de cualquier clase o de ninguna. MUST coincidir con `totalElements` de
`GET /api/entries?pending=true`. Sin sesión MUST responder `401`.

#### Scenario: Con pendientes
- **WHEN** el propietario tiene 3 entradas pendientes y 2 completas
- **THEN** recibe `200` con `count` `3`

#### Scenario: Al día
- **WHEN** el propietario no tiene entradas o todas están completas
- **THEN** recibe `200` con `count` `0`

#### Scenario: Solo las suyas
- **WHEN** otro propietario tiene entradas pendientes
- **THEN** no cuentan

#### Scenario: Sin sesión
- **WHEN** se pide sin sesión
- **THEN** recibe `401` en Problem Details
