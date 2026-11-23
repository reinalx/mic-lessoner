## ADDED Requirements

### Requirement: Listar todas las entradas
El sistema SHALL devolver en `GET /api/entries` las entradas del propietario autenticado, de cualquier clase o de
ninguna, con `200` y el cuerpo `{ items, page, size, totalElements, totalPages }`. Cada elemento de `items` SHALL tener
la misma forma y los mismos valores que la entrada que devuelven el registro y la edición: `id`, `originalText`,
`correctedText`, `explanation`, `pending`, `tags` (ordenadas por nombre), `classSessionId`, `occurredAt`, `createdAt`
y `updatedAt`.

#### Scenario: Entradas de varias clases y sin clase
- **WHEN** el propietario tiene dos entradas de una clase finalizada, una de la clase en curso y una sin clase, y pide
  `GET /api/entries`
- **THEN** la respuesta es `200` con las cuatro entradas en `items` y `totalElements` `4`

#### Scenario: Cada entrada con todos sus datos
- **WHEN** una entrada tiene explicación y las etiquetas «Tiempos verbales» y «Gramática»
- **THEN** su elemento trae `explanation`, `pending` `false` y `tags` en el orden «Gramática», «Tiempos verbales»,
  igual que la respuesta de su registro

#### Scenario: Entrada pendiente
- **WHEN** una entrada no tiene explicación o no tiene etiquetas
- **THEN** su elemento trae `pending` `true`

#### Scenario: Sin entradas
- **WHEN** el propietario no tiene ninguna entrada
- **THEN** la respuesta es `200` con `items` vacío, `totalElements` `0` y `totalPages` `0`

### Requirement: Orden de la más reciente a la más antigua
Las entradas SHALL salir ordenadas por `occurredAt` descendente; a igual `occurredAt`, por `createdAt` descendente y,
a igual `createdAt`, por `id` descendente, de forma que el orden sea total y estable entre páginas. El orden MUST NOT
poder cambiarse desde la petición.

#### Scenario: De la más reciente a la más antigua
- **WHEN** el propietario registró entradas el 3 de octubre, ayer a las 19:05 y hoy a las 18:20, 18:41 y 18:43
- **THEN** `items` las trae en el orden hoy 18:43, 18:41, 18:20, ayer 19:05 y 3 de octubre

#### Scenario: Misma fecha
- **WHEN** dos entradas tienen la misma `occurredAt`
- **THEN** sale antes la de `createdAt` más reciente y, si también coincide, la de `id` mayor

### Requirement: Listado por páginas
El listado SHALL paginarse con `page` (desde `0`, `0` por defecto) y `size` (de `1` a `50`, `20` por defecto), y la
respuesta SHALL indicar `page`, `size`, `totalElements` (entradas del propietario) y `totalPages`. Recorriendo las
páginas en orden, cada entrada SHALL salir una sola vez. Un `page` o un `size` fuera de rango o no numérico MUST
responder `400` con el código `VALIDATION_ERROR`.

#### Scenario: Páginas sin repeticiones
- **WHEN** el propietario tiene 45 entradas y pide `page` `0`, `1` y `2` con `size` `20`
- **THEN** las páginas traen 20, 20 y 5 entradas, todas distintas y en el orden del listado, con `totalElements` `45`
  y `totalPages` `3`

#### Scenario: Tamaño por defecto
- **WHEN** el propietario tiene 25 entradas y pide `GET /api/entries` sin parámetros
- **THEN** la respuesta trae las 20 más recientes, con `page` `0`, `size` `20` y `totalPages` `2`

#### Scenario: Página más allá de la última
- **WHEN** el propietario tiene 5 entradas y pide `page` `3`
- **THEN** la respuesta es `200` con `items` vacío y `totalElements` `5`

#### Scenario: Parámetros no válidos
- **WHEN** se pide el listado con `size` `0`, `size` `51`, `page` `-1` o `page` `abc`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

### Requirement: Listado solo del propietario autenticado
El listado SHALL incluir únicamente las entradas del propietario autenticado y MUST NOT incluir, ni contar en
`totalElements`, entradas de otro propietario. Sin sesión válida SHALL responder `401`.

#### Scenario: Entradas de otro propietario
- **WHEN** existen entradas de otro propietario y el propietario autenticado pide el listado
- **THEN** ninguna de ellas aparece en `items` ni cuenta en `totalElements`

#### Scenario: Sin sesión
- **WHEN** se pide `GET /api/entries` sin sesión
- **THEN** la respuesta es `401` con Problem Details

### Requirement: Listado ampliable con filtros y búsqueda
El listado SHALL poder recibir en el futuro criterios de filtro y de búsqueda como parámetros de consulta opcionales
de `GET /api/entries`, sin cambiar su ruta, su orden ni la forma de su respuesta; `totalElements` SHALL contar siempre
las entradas que cumplen los criterios de la petición. Un cliente que no envíe criterios SHALL recibir todas las
entradas del propietario.

#### Scenario: Petición sin criterios
- **WHEN** se pide el listado sin ningún parámetro distinto de `page` y `size`
- **THEN** `items` y `totalElements` corresponden a todas las entradas del propietario
