## Purpose

Registrar las entradas de Lessoner: lo que el propietario dijo mal y cómo se dice correctamente, con una explicación
opcional. Cubre el alta rápida, la fecha automática, el estado «pendiente de completar», los reintentos sin duplicados
y la pertenencia de cada entrada a su propietario.

## ADDED Requirements

### Requirement: Registro de una entrada
El sistema SHALL registrar una entrada cuando recibe en `POST /api/entries` la frase que se dijo (`originalText`) y la
forma correcta (`correctedText`), con una sesión válida, el token CSRF y la cabecera `Idempotency-Key`. La explicación
(`explanation`) SHALL ser opcional. SHALL quitar los espacios al principio y al final de cada texto antes de guardarlo,
y SHALL tratar una explicación vacía o solo con espacios como ausente. SHALL responder `201` con la entrada creada:
`id`, `originalText`, `correctedText`, `explanation` (`null` si no tiene), `pending`, `occurredAt`, `createdAt` y
`updatedAt`.

#### Scenario: Entrada con las dos frases
- **WHEN** se envía `POST /api/entries` con `originalText` «I have 30 years», `correctedText` «I am 30 years old», sin
  `explanation`, una clave de idempotencia nueva, sesión y token CSRF
- **THEN** la respuesta es `201` con un `id` nuevo, las dos frases tal cual, `explanation` `null` y `pending` `true`

#### Scenario: Entrada con explicación
- **WHEN** se envía además `explanation` «Age goes with the verb to be»
- **THEN** la respuesta es `201` con esa `explanation` y `pending` `false`

#### Scenario: Espacios alrededor
- **WHEN** se envía `originalText` «  I have 30 years  » y `explanation` con solo espacios
- **THEN** la entrada se guarda y se devuelve con `originalText` «I have 30 years» y `explanation` `null`

### Requirement: Campos obligatorios y límites
El sistema SHALL rechazar con `400` en Problem Details, `code` `VALIDATION_ERROR`, la petición en la que falte
`originalText` o `correctedText`, esté vacía o solo tenga espacios, o supere 500 caracteres, o en la que `explanation`
supere 2000 caracteres. La respuesta SHALL indicar en `errors` cada campo que no vale, por su nombre, y MUST NOT crear
ninguna entrada.

#### Scenario: Falta la forma correcta
- **WHEN** se envía `POST /api/entries` con `originalText` y con `correctedText` vacío
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error en `errors` con `field` `correctedText`
- **AND** no se crea ninguna entrada

#### Scenario: Faltan las dos frases
- **WHEN** se envía `originalText` y `correctedText` solo con espacios
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y errores para `originalText` y `correctedText`

#### Scenario: Explicación demasiado larga
- **WHEN** se envía una `explanation` de 2001 caracteres
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `explanation`

### Requirement: Fecha automática
El sistema SHALL fijar la fecha y hora de la entrada (`occurredAt`) en el momento en que la registra, con su propio
reloj, y SHALL fijar `createdAt` y `updatedAt` al mismo instante. La petición MUST NOT permitir indicar ninguna de esas
fechas: si el cuerpo trae alguna, SHALL ignorarla.

#### Scenario: Fecha del registro
- **WHEN** se registra una entrada
- **THEN** `occurredAt`, `createdAt` y `updatedAt` son iguales y corresponden al momento del registro, en UTC

#### Scenario: El cliente intenta fijar la fecha
- **WHEN** el cuerpo incluye `occurredAt` con una fecha de la semana pasada
- **THEN** la respuesta es `201` y `occurredAt` es el momento del registro

### Requirement: Pendiente de completar
El sistema SHALL marcar con `pending` `true` la entrada a la que le faltan datos para estar completa, y con `false` la
que los tiene. Por ahora, una entrada está pendiente si no tiene explicación.

#### Scenario: Sin explicación
- **WHEN** se registra una entrada sin `explanation`
- **THEN** la respuesta tiene `pending` `true`

#### Scenario: Con explicación
- **WHEN** se registra una entrada con `explanation`
- **THEN** la respuesta tiene `pending` `false`

### Requirement: Reintentos sin duplicados
El sistema SHALL exigir en `POST /api/entries` la cabecera `Idempotency-Key` con un UUID que genera el cliente para
cada entrada, y SHALL recordar la clave de cada entrada registrada, por propietario. Si recibe una clave que ya usó ese
propietario con el mismo contenido (las frases y la explicación, sin contar los espacios alrededor), SHALL responder
`200` con la entrada registrada entonces, sin crear otra ni modificarla. Si la recibe con otro contenido, SHALL
responder `409` en Problem Details con `code` `IDEMPOTENCY_KEY_REUSED`, sin crear ni modificar nada. Si falta la
cabecera o no es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR` y un error con `field`
`Idempotency-Key`. Las peticiones simultáneas con la misma clave MUST NOT crear más de una entrada.

#### Scenario: Reintento tras un fallo
- **WHEN** se repite `POST /api/entries` con la misma clave y el mismo contenido que una petición que ya registró la
  entrada
- **THEN** la respuesta es `200` con el mismo `id` y las mismas fechas que la primera
- **AND** sigue habiendo una sola entrada con esa clave

#### Scenario: Misma clave con otro contenido
- **WHEN** se envía una clave ya usada con otro `correctedText`
- **THEN** la respuesta es `409` con `code` `IDEMPOTENCY_KEY_REUSED`
- **AND** la entrada registrada con esa clave no cambia

#### Scenario: Reintentos simultáneos
- **WHEN** llegan a la vez varias peticiones con la misma clave y el mismo contenido
- **THEN** se crea una sola entrada, una respuesta es `201` y las demás son `200` con el mismo `id`

#### Scenario: Sin clave de idempotencia
- **WHEN** se envía `POST /api/entries` sin la cabecera `Idempotency-Key`, o con un valor que no es un UUID
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `Idempotency-Key`
- **AND** no se crea ninguna entrada

### Requirement: Entradas del propietario autenticado
El sistema SHALL guardar cada entrada a nombre del propietario de la sesión, sin admitir que la petición lo indique.
Las claves de idempotencia SHALL valer solo dentro de cada propietario: la misma clave de otro propietario MUST NOT
devolver ni bloquear sus entradas. Sin sesión válida, SHALL responder `401` (`UNAUTHENTICATED` o `SESSION_EXPIRED`), y
sin token CSRF, `403` con `code` `ACCESS_DENIED`, sin crear nada.

#### Scenario: Entrada del propietario
- **WHEN** se registra una entrada con una sesión válida
- **THEN** la entrada queda guardada a nombre del propietario de esa sesión

#### Scenario: Clave usada por otro propietario
- **WHEN** existe una entrada de otro propietario con una clave y el propietario de la sesión registra una entrada con
  esa misma clave
- **THEN** la respuesta es `201` con una entrada nueva suya

#### Scenario: Sin sesión
- **WHEN** se envía `POST /api/entries` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED` y no se crea ninguna entrada

#### Scenario: Sin token CSRF
- **WHEN** se envía `POST /api/entries` con sesión pero sin la cabecera `X-XSRF-TOKEN`
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED` y no se crea ninguna entrada

### Requirement: Contrato ampliable
El contrato de entradas SHALL poder ampliarse sin romper a los clientes existentes: los campos que se añadan a
`RegisterEntryRequest` SHALL ser opcionales y con un valor por defecto que reproduzca el comportamiento actual, y el
sistema SHALL ignorar las propiedades que no conozca en el cuerpo de la petición. La regla de `pending` SHALL poder
cambiar sin cambiar el nombre ni el tipo del campo.

#### Scenario: Propiedad desconocida en la petición
- **WHEN** se envía `POST /api/entries` con una propiedad que el contrato no define, además de las dos frases
- **THEN** la respuesta es `201` y la propiedad se ignora
