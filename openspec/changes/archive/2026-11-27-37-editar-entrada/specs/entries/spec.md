## ADDED Requirements

### Requirement: Edición de una entrada
El sistema SHALL modificar una entrada del propietario cuando recibe en `PATCH /api/entries/{id}`, con una sesión
válida y el token CSRF, uno o varios de estos campos: la frase que se dijo (`originalText`), la forma correcta
(`correctedText`) y la explicación (`explanation`). Un campo ausente o con `null` SHALL conservar su valor. SHALL
quitar los espacios al principio y al final de cada texto antes de guardarlo, y una `explanation` vacía o solo con
espacios SHALL quitar la explicación. SHALL responder `200` con la entrada tal como queda, con los mismos campos que
devuelve el alta: `id`, `originalText`, `correctedText`, `explanation` (`null` si no tiene), `pending`, `occurredAt`,
`createdAt` y `updatedAt`.

#### Scenario: Corregir la forma correcta
- **WHEN** se envía `PATCH /api/entries/{id}` de una entrada propia solo con `correctedText` «I am 30 years old»
- **THEN** la respuesta es `200` con ese `correctedText`
- **AND** `originalText` y `explanation` siguen como estaban

#### Scenario: Corregir las dos frases y la explicación
- **WHEN** se envían a la vez `originalText`, `correctedText` y `explanation` nuevos
- **THEN** la respuesta es `200` con los tres valores nuevos

#### Scenario: Espacios alrededor
- **WHEN** se envía `originalText` «  I have 30 years  »
- **THEN** la entrada queda con `originalText` «I have 30 years»

#### Scenario: Quitar la explicación
- **WHEN** se envía `explanation` vacía o solo con espacios a una entrada que tenía explicación
- **THEN** la respuesta es `200` con `explanation` `null`

#### Scenario: Cuerpo sin cambios
- **WHEN** se envía `PATCH /api/entries/{id}` con un cuerpo vacío (`{}`)
- **THEN** la respuesta es `200` con la entrada sin ningún cambio

### Requirement: Campos válidos al editar
El sistema SHALL aplicar a los campos que se envían los mismos límites que en el alta: `originalText` y `correctedText`
no pueden estar vacíos ni tener solo espacios, ni superar 500 caracteres, y `explanation` no puede superar 2000
caracteres. Si algún campo no vale, SHALL responder `400` en Problem Details con `code` `VALIDATION_ERROR` y un error en
`errors` por cada campo que no vale, por su nombre, y MUST NOT cambiar nada de la entrada, tampoco los campos que sí
valían.

#### Scenario: Forma correcta en blanco
- **WHEN** se envía `correctedText` solo con espacios y una `explanation` válida
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `correctedText`
- **AND** la entrada no cambia, tampoco su explicación ni su `updatedAt`

#### Scenario: Explicación demasiado larga
- **WHEN** se envía una `explanation` de 2001 caracteres
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `explanation`

### Requirement: La fecha de la entrada no se edita
La fecha y hora de la entrada (`occurredAt`), que es la de cuando se apuntó, y su fecha de creación (`createdAt`) MUST
NOT cambiar al editarla. Si el cuerpo trae alguna fecha, el sistema SHALL ignorarla.

#### Scenario: Se edita la entrada
- **WHEN** se edita una entrada registrada la semana pasada
- **THEN** `occurredAt` y `createdAt` son los mismos que antes de editarla

#### Scenario: El cliente intenta cambiar la fecha
- **WHEN** el cuerpo incluye `occurredAt` con otra fecha, además de un `correctedText` nuevo
- **THEN** la respuesta es `200` con el `correctedText` nuevo y el `occurredAt` de siempre

### Requirement: Pendiente recalculado al editar
Tras cada edición, el sistema SHALL calcular `pending` con la misma regla que en el alta, a partir de cómo queda la
entrada: hoy, una entrada está pendiente si no tiene explicación. Al completar lo que le faltaba, la entrada SHALL
dejar de estar pendiente.

#### Scenario: Completar la explicación
- **WHEN** se envía `explanation` «Age goes with the verb to be» a una entrada pendiente
- **THEN** la respuesta es `200` con esa `explanation` y `pending` `false`

#### Scenario: Quitar la explicación de una entrada completa
- **WHEN** se envía `explanation` vacía a una entrada que no estaba pendiente
- **THEN** la respuesta es `200` con `pending` `true`

#### Scenario: Corregir una frase de una pendiente
- **WHEN** se envía solo `correctedText` a una entrada sin explicación
- **THEN** la respuesta es `200` y la entrada sigue con `pending` `true`

### Requirement: Fecha de la última modificación
Cuando una edición cambia algún valor de la entrada, el sistema SHALL fijar `updatedAt` en el momento de la edición,
con su propio reloj. Si la edición no cambia ningún valor (los textos, ya sin los espacios de alrededor, son los que
tenía), `updatedAt` MUST NOT cambiar.

#### Scenario: Edición con cambios
- **WHEN** se edita la explicación de una entrada
- **THEN** `updatedAt` es el momento de la edición, en UTC, y es posterior a `createdAt`

#### Scenario: Edición sin cambios
- **WHEN** se envía la misma `correctedText` que ya tenía la entrada
- **THEN** la respuesta es `200` y `updatedAt` no cambia

#### Scenario: Reintento de una edición
- **WHEN** se repite la misma petición `PATCH` después de que la primera se aplicara
- **THEN** la respuesta es `200` con la misma entrada y el mismo `updatedAt` que dejó la primera

### Requirement: Solo las entradas del propietario
El sistema SHALL editar solo entradas del propietario de la sesión. Si la entrada no existe o es de otro propietario,
SHALL responder `404` en Problem Details con `code` `ENTRY_NOT_FOUND`, igual en los dos casos, sin cambiar nada. Si el
`id` no es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR` y un error con `field` `id`. Sin sesión válida,
SHALL responder `401` (`UNAUTHENTICATED` o `SESSION_EXPIRED`), y sin token CSRF, `403` con `code` `ACCESS_DENIED`, sin
cambiar nada.

#### Scenario: Entrada de otro propietario
- **WHEN** se envía `PATCH /api/entries/{id}` con el `id` de una entrada de otro propietario
- **THEN** la respuesta es `404` con `code` `ENTRY_NOT_FOUND`
- **AND** esa entrada no cambia

#### Scenario: Entrada que no existe
- **WHEN** se envía `PATCH /api/entries/{id}` con un UUID que no es de ninguna entrada
- **THEN** la respuesta es `404` con `code` `ENTRY_NOT_FOUND`

#### Scenario: Identificador que no es un UUID
- **WHEN** se envía `PATCH /api/entries/abc`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `id`

#### Scenario: Sin sesión
- **WHEN** se envía `PATCH /api/entries/{id}` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED` y la entrada no cambia

#### Scenario: Sin token CSRF
- **WHEN** se envía `PATCH /api/entries/{id}` con sesión pero sin la cabecera `X-XSRF-TOKEN`
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED` y la entrada no cambia

### Requirement: Ediciones simultáneas
Dos ediciones de la misma entrada que llegan a la vez SHALL aplicarse una detrás de otra: cada una parte de la entrada
tal como la dejó la anterior, de modo que una edición de un campo MUST NOT deshacer la edición de otro campo hecha a la
vez.

#### Scenario: Dos campos a la vez
- **WHEN** llegan a la vez una edición solo de `explanation` y otra solo de `correctedText` de la misma entrada
- **THEN** la entrada queda con la explicación y la forma correcta nuevas

### Requirement: La edición se conserva en los reintentos del alta
Editar una entrada MUST NOT cambiar cómo se reconoce el reintento de su alta: si después llega otra vez el
`POST /api/entries` original, con la misma clave y el mismo contenido que se registró, el sistema SHALL responder `200`
con la entrada tal como está ahora, sin deshacer la edición ni crear otra.

#### Scenario: Reintento del alta tras editar
- **WHEN** se edita la explicación de una entrada y después se repite su `POST /api/entries` original
- **THEN** la respuesta es `200` con el mismo `id` y la explicación editada
- **AND** sigue habiendo una sola entrada

### Requirement: Edición ampliable
El contrato de edición SHALL poder ampliarse sin romper a los clientes existentes: los campos que se añadan a
`EditEntryRequest` SHALL ser opcionales, y su ausencia SHALL conservar el valor que tenga la entrada. El sistema SHALL
ignorar las propiedades que no conozca en el cuerpo de la petición.

#### Scenario: Propiedad desconocida
- **WHEN** se envía `PATCH /api/entries/{id}` con una propiedad que el contrato no define, además de `correctedText`
- **THEN** la respuesta es `200`, cambia `correctedText` y la propiedad se ignora
