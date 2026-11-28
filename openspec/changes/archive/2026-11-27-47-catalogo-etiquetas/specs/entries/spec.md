## ADDED Requirements

### Requirement: Etiquetas al registrar una entrada
El sistema SHALL aceptar en `POST /api/entries` la lista opcional `tagIds` con los identificadores de una o varias
etiquetas del propietario, y SHALL guardar la entrada con esas etiquetas. Sin `tagIds`, con `null` o con una lista
vacía, la entrada SHALL quedar sin etiquetas. Un identificador repetido SHALL contar una vez. Si alguno no es de una
etiqueta del propietario (no existe o es de otro propietario), el sistema SHALL responder `404` en Problem Details con
`code` `TAG_NOT_FOUND` y la lista de los que faltan en `details.tagIds`, y MUST NOT crear la entrada.

#### Scenario: Entrada con dos etiquetas
- **WHEN** se registra una entrada con `tagIds` igual a los `id` de Preposiciones y Gramática
- **THEN** la respuesta es `201` y `tags` contiene esas dos etiquetas

#### Scenario: Entrada sin etiquetas
- **WHEN** se registra una entrada sin `tagIds`, o con `tagIds` vacío
- **THEN** la respuesta es `201` con `tags` vacío

#### Scenario: Etiqueta repetida
- **WHEN** se registra una entrada con el `id` de Gramática dos veces en `tagIds`
- **THEN** la respuesta es `201` y `tags` contiene Gramática una sola vez

#### Scenario: Etiqueta de otro propietario
- **WHEN** se registra una entrada con `tagIds` que incluye el `id` de una etiqueta de otro propietario
- **THEN** la respuesta es `404` con `code` `TAG_NOT_FOUND` y `details.tagIds` con ese `id`
- **AND** no se crea ninguna entrada

#### Scenario: Etiqueta que no existe
- **WHEN** se registra una entrada con el `id` de Gramática y un UUID que no es de ninguna etiqueta
- **THEN** la respuesta es `404` con `code` `TAG_NOT_FOUND` y `details.tagIds` solo con ese UUID

### Requirement: Etiquetas al editar una entrada
El sistema SHALL aceptar en `PATCH /api/entries/{id}` el campo opcional `tagIds`. Ausente o con `null`, SHALL
conservar las etiquetas de la entrada; con una lista vacía, SHALL quitarlas todas; con una lista, SHALL dejar la
entrada exactamente con esas etiquetas. Si alguna no es de una etiqueta del propietario, SHALL responder `404` en
Problem Details con `code` `TAG_NOT_FOUND` y `details.tagIds`, y MUST NOT cambiar nada de la entrada, tampoco los demás
campos enviados. Si la entrada no existe o es de otro propietario, SHALL responder `404` con `code` `ENTRY_NOT_FOUND`,
como sin etiquetas. `updatedAt` SHALL cambiar cuando cambia el conjunto de etiquetas, y MUST NOT cambiar si se envían
las mismas etiquetas, aunque sea en otro orden.

#### Scenario: Sustituir las etiquetas
- **WHEN** a una entrada con Gramática se le envía `tagIds` con Preposiciones y Artículos
- **THEN** la respuesta es `200` con `tags` Artículos y Preposiciones, sin Gramática

#### Scenario: Quitar todas las etiquetas
- **WHEN** se envía `tagIds` vacío a una entrada con etiquetas
- **THEN** la respuesta es `200` con `tags` vacío

#### Scenario: Editar sin tocar las etiquetas
- **WHEN** se envía solo `correctedText` a una entrada con Gramática
- **THEN** la respuesta es `200` y la entrada sigue con Gramática

#### Scenario: Las mismas etiquetas en otro orden
- **WHEN** a una entrada con Gramática y Preposiciones se le envía `tagIds` con Preposiciones y Gramática
- **THEN** la respuesta es `200` y `updatedAt` no cambia

#### Scenario: Etiqueta de otro propietario al editar
- **WHEN** se envía `tagIds` con una etiqueta de otro propietario y un `correctedText` nuevo
- **THEN** la respuesta es `404` con `code` `TAG_NOT_FOUND`
- **AND** la entrada no cambia, tampoco su `correctedText` ni su `updatedAt`

### Requirement: Etiquetas de la entrada en las respuestas
Toda respuesta que devuelve una entrada SHALL incluir `tags`: la lista de sus etiquetas, cada una con `id`, `name` y
`color`, en orden alfabético en español sin distinguir mayúsculas ni tildes, y vacía si la entrada no tiene ninguna.

#### Scenario: Orden de las etiquetas de una entrada
- **WHEN** se registra una entrada con Vocabulario, Artículos y Gramática
- **THEN** `tags` trae Artículos, Gramática y Vocabulario, en ese orden, cada una con su `id`, `name` y `color`

#### Scenario: Entrada editada
- **WHEN** se edita la explicación de una entrada con Preposiciones
- **THEN** la respuesta `200` trae `tags` con Preposiciones

## MODIFIED Requirements

### Requirement: Registro de una entrada
El sistema SHALL registrar una entrada cuando recibe en `POST /api/entries` la frase que se dijo (`originalText`) y la
forma correcta (`correctedText`), con una sesión válida, el token CSRF y la cabecera `Idempotency-Key`. La explicación
(`explanation`) SHALL ser opcional. SHALL quitar los espacios al principio y al final de cada texto antes de guardarlo,
y SHALL tratar una explicación vacía o solo con espacios como ausente. SHALL responder `201` con la entrada creada:
`id`, `originalText`, `correctedText`, `explanation` (`null` si no tiene), `tags`, `pending`, `occurredAt`, `createdAt`
y `updatedAt`.

#### Scenario: Entrada con las dos frases
- **WHEN** se envía `POST /api/entries` con `originalText` «I have 30 years», `correctedText` «I am 30 years old», sin
  `explanation`, una clave de idempotencia nueva, sesión y token CSRF
- **THEN** la respuesta es `201` con un `id` nuevo, las dos frases tal cual, `explanation` `null` y `pending` `true`

#### Scenario: Entrada con explicación y etiquetas
- **WHEN** se envía además `explanation` «Age goes with the verb to be» y `tagIds` con el `id` de Gramática
- **THEN** la respuesta es `201` con esa `explanation`, Gramática en `tags` y `pending` `false`

#### Scenario: Espacios alrededor
- **WHEN** se envía `originalText` «  I have 30 years  » y `explanation` con solo espacios
- **THEN** la entrada se guarda y se devuelve con `originalText` «I have 30 years» y `explanation` `null`

### Requirement: Pendiente de completar
El sistema SHALL marcar con `pending` `true` la entrada a la que le faltan datos para estar completa, y con `false` la
que los tiene. Una entrada está pendiente si no tiene explicación o si no tiene ninguna etiqueta.

#### Scenario: Sin explicación
- **WHEN** se registra una entrada con etiquetas y sin `explanation`
- **THEN** la respuesta tiene `pending` `true`

#### Scenario: Sin etiquetas
- **WHEN** se registra una entrada con `explanation` y sin etiquetas
- **THEN** la respuesta tiene `pending` `true`

#### Scenario: Con explicación y etiquetas
- **WHEN** se registra una entrada con `explanation` y al menos una etiqueta
- **THEN** la respuesta tiene `pending` `false`

### Requirement: Reintentos sin duplicados
El sistema SHALL exigir en `POST /api/entries` la cabecera `Idempotency-Key` con un UUID que genera el cliente para
cada entrada, y SHALL recordar la clave de cada entrada registrada, por propietario. Si recibe una clave que ya usó ese
propietario con el mismo contenido (las frases y la explicación, sin contar los espacios alrededor, y el mismo conjunto
de etiquetas, en cualquier orden), SHALL responder `200` con la entrada registrada entonces, sin crear otra ni
modificarla. Si la recibe con otro contenido, SHALL responder `409` en Problem Details con `code`
`IDEMPOTENCY_KEY_REUSED`, sin crear ni modificar nada. Si falta la cabecera o no es un UUID, SHALL responder `400` con
`code` `VALIDATION_ERROR` y un error con `field` `Idempotency-Key`. Las peticiones simultáneas con la misma clave MUST
NOT crear más de una entrada.

#### Scenario: Reintento tras un fallo
- **WHEN** se repite `POST /api/entries` con la misma clave y el mismo contenido que una petición que ya registró la
  entrada
- **THEN** la respuesta es `200` con el mismo `id` y las mismas fechas que la primera
- **AND** sigue habiendo una sola entrada con esa clave

#### Scenario: Reintento con las etiquetas en otro orden
- **WHEN** se repite `POST /api/entries` con la misma clave, las mismas frases y las mismas etiquetas en otro orden
- **THEN** la respuesta es `200` con el mismo `id`

#### Scenario: Misma clave con otro contenido
- **WHEN** se envía una clave ya usada con otro `correctedText`
- **THEN** la respuesta es `409` con `code` `IDEMPOTENCY_KEY_REUSED`
- **AND** la entrada registrada con esa clave no cambia

#### Scenario: Misma clave con otras etiquetas
- **WHEN** se envía una clave ya usada con las mismas frases y otra etiqueta
- **THEN** la respuesta es `409` con `code` `IDEMPOTENCY_KEY_REUSED`

#### Scenario: Reintentos simultáneos
- **WHEN** llegan a la vez varias peticiones con la misma clave y el mismo contenido
- **THEN** se crea una sola entrada, una respuesta es `201` y las demás son `200` con el mismo `id`

#### Scenario: Sin clave de idempotencia
- **WHEN** se envía `POST /api/entries` sin la cabecera `Idempotency-Key`, o con un valor que no es un UUID
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `Idempotency-Key`
- **AND** no se crea ninguna entrada

### Requirement: Pendiente recalculado al editar
Tras cada edición, el sistema SHALL calcular `pending` con la misma regla que en el alta, a partir de cómo queda la
entrada: una entrada está pendiente si no tiene explicación o si no tiene ninguna etiqueta. Al completar lo que le
faltaba, la entrada SHALL dejar de estar pendiente.

#### Scenario: Completar la explicación
- **WHEN** se envía `explanation` «Age goes with the verb to be» a una entrada pendiente que ya tiene etiquetas
- **THEN** la respuesta es `200` con esa `explanation` y `pending` `false`

#### Scenario: Completar la explicación sin etiquetas
- **WHEN** se envía `explanation` a una entrada sin explicación y sin etiquetas
- **THEN** la respuesta es `200` y la entrada sigue con `pending` `true`

#### Scenario: Completar las etiquetas
- **WHEN** se envía `tagIds` con Gramática a una entrada con explicación y sin etiquetas
- **THEN** la respuesta es `200` con `pending` `false`

#### Scenario: Quitar la explicación de una entrada completa
- **WHEN** se envía `explanation` vacía a una entrada que no estaba pendiente
- **THEN** la respuesta es `200` con `pending` `true`

#### Scenario: Quitar las etiquetas de una entrada completa
- **WHEN** se envía `tagIds` vacío a una entrada que no estaba pendiente
- **THEN** la respuesta es `200` con `pending` `true`

#### Scenario: Corregir una frase de una pendiente
- **WHEN** se envía solo `correctedText` a una entrada sin explicación
- **THEN** la respuesta es `200` y la entrada sigue con `pending` `true`
