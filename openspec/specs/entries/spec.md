# entries Specification

## Purpose
TBD - created by archiving change 18-entradas-clase-activa. Update Purpose after archive.

## Requirements

### Requirement: Entradas registradas durante una clase en curso
Cuando se registra una entrada con `POST /api/entries` y el propietario autenticado tiene una clase en curso, el
sistema SHALL asociar la entrada a esa clase. La petición MAY indicar la clase en `classSession`, pero con una clase en
curso solo SHALL aceptarse que no la indique o que indique esa misma clase (`classSession.id` igual a su `id`). Si
indica otra clase o «sin clase» (`classSession.id` `null`), el sistema SHALL responder `409` en Problem Details con
`code` `CLASS_SESSION_ALREADY_ACTIVE` y la clase en curso en `details.activeSession`, con la misma forma que la
respuesta de `GET /api/class-sessions/active`, y MUST NOT registrar la entrada. Si el propietario no tiene ninguna
clase en curso y la petición no indica la clase, la entrada SHALL quedar sin clase. Una clase en curso de otro
propietario MUST NOT recibir entradas.

#### Scenario: Entrada apuntada durante la clase
- **WHEN** el propietario tiene en curso la clase «Clase con Sarah» y registra una entrada sin `classSession`
- **THEN** la respuesta es `201` con `classSessionId` igual al `id` de «Clase con Sarah»

#### Scenario: Indica la clase en curso
- **WHEN** el propietario tiene en curso «Clase con Sarah» y registra una entrada con `classSession.id` igual a su `id`
- **THEN** la respuesta es `201` con `classSessionId` igual al `id` de «Clase con Sarah»

#### Scenario: Elige otra clase con una clase en curso
- **WHEN** el propietario tiene una clase en curso y registra una entrada con `classSession.id` igual al `id` de una
  clase suya ya finalizada
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE` y `details.activeSession` igual a la clase
  en curso
- **AND** no se registra ninguna entrada

#### Scenario: Elige «sin clase» con una clase en curso
- **WHEN** el propietario tiene una clase en curso y registra una entrada con `classSession.id` `null`
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE` y no se registra ninguna entrada

#### Scenario: Entrada sin clase en curso
- **WHEN** el propietario no tiene ninguna clase en curso y registra una entrada sin `classSession`
- **THEN** la respuesta es `201` con `classSessionId` `null`

#### Scenario: Clase en curso de otro propietario
- **WHEN** otro propietario tiene una clase en curso y el propietario autenticado, sin clase en curso, registra una
  entrada sin `classSession`
- **THEN** la respuesta es `201` con `classSessionId` `null`

### Requirement: Clase de la entrada en la respuesta
El sistema SHALL incluir en cada entrada que devuelve el campo `classSessionId`, con el `id` de la clase a la que
pertenece o `null` si no pertenece a ninguna. El campo SHALL estar siempre presente, aunque valga `null`.

#### Scenario: Reintento tras finalizar la clase
- **WHEN** una entrada se registró durante una clase, esa clase se finaliza y se repite el `POST /api/entries` con la
  misma `Idempotency-Key` y el mismo contenido
- **THEN** la respuesta es `200` con la misma entrada y el mismo `classSessionId` que la primera vez

#### Scenario: Forma estable
- **WHEN** se registra una entrada sin clase en curso
- **THEN** la respuesta incluye la propiedad `classSessionId` con valor `null`

### Requirement: La entrada queda dentro del horario de su clase
El sistema MUST NOT asociar una entrada a una clase cuya hora de fin sea anterior a la fecha de la entrada
(`occurredAt`), tampoco cuando la clase se finaliza o se sustituye por otra en el mismo momento en que se registra la
entrada. En ese caso la entrada queda en la clase que siga en curso al registrarla, o sin clase.

#### Scenario: Finalizar la clase y registrar a la vez
- **WHEN** el propietario empieza otra clase con «Finalizarla y empezar otra» y, a la vez, registra una entrada
- **THEN** la entrada queda en la clase anterior con `occurredAt` no posterior a su hora de fin, o en la nueva con
  `occurredAt` no anterior a su hora de inicio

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

### Requirement: Eliminar una entrada
El sistema SHALL eliminar en `DELETE /api/entries/{id}` la entrada del propietario autenticado, sin pedir confirmación,
y responder `204` sin cuerpo. Si la entrada ya está eliminada y aún se puede recuperar, SHALL volver a responder `204`.
Si no existe, pertenece a otro propietario o ya no se puede recuperar, SHALL responder `404` con el código
`ENTRY_NOT_FOUND`, igual en todos los casos. Un `id` que no sea un UUID MUST responder `400` con `VALIDATION_ERROR`
(`field` `id`). Sin sesión SHALL responder `401`, y sin token CSRF, `403`.

#### Scenario: Eliminar una entrada
- **WHEN** el propietario pide `DELETE /api/entries/{id}` de una de sus entradas
- **THEN** la respuesta es `204` y la entrada deja de aparecer en el listado de entradas

#### Scenario: Repetir la eliminación
- **WHEN** se repite `DELETE /api/entries/{id}` de la entrada que se acaba de eliminar
- **THEN** la respuesta vuelve a ser `204`

#### Scenario: Entrada de otro propietario
- **WHEN** el propietario pide eliminar una entrada de otro propietario
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND` y la entrada sigue intacta

#### Scenario: Entrada inexistente o id no válido
- **WHEN** se pide eliminar un UUID que no es de ninguna entrada, o el `id` `abc`
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND`, o `400` con `VALIDATION_ERROR` y `field` `id`

#### Scenario: Sin sesión o sin CSRF
- **WHEN** se pide `DELETE /api/entries/{id}` sin sesión, o con sesión pero sin token CSRF
- **THEN** la respuesta es `401`, o `403`, y la entrada sigue intacta

### Requirement: Deshacer la eliminación
El sistema SHALL recuperar en `POST /api/entries/{id}/restore` una entrada eliminada del propietario autenticado y
responder `200` con la entrada exactamente como estaba antes de eliminarla: el mismo `id`, textos, explicación,
etiquetas, clase, `occurredAt`, `createdAt` y `updatedAt`, con la misma forma que la respuesta de la edición. La entrada
recuperada SHALL volver a aparecer y a contar en todas partes, en su sitio. Si la entrada no está eliminada, SHALL
responder `200` con ella sin cambiarla. Si no existe, es de otro propietario o ya no se puede recuperar, SHALL
responder `404` con `ENTRY_NOT_FOUND`. Los errores de `id`, sesión y CSRF SHALL ser los mismos que al eliminar.

#### Scenario: Deshacer
- **WHEN** el propietario elimina una entrada de la clase «Clase del vie 21 nov», con explicación y las etiquetas
  «Gramática» y «Tiempos verbales», y pide `POST /api/entries/{id}/restore`
- **THEN** la respuesta es `200` con la entrada igual que antes de eliminarla y vuelve a aparecer en el listado y en
  su clase, en el mismo orden que tenía

#### Scenario: Deshacer dos veces
- **WHEN** se repite `POST /api/entries/{id}/restore` tras recuperarla
- **THEN** la respuesta vuelve a ser `200` con la misma entrada

#### Scenario: Entrada de otro propietario
- **WHEN** el propietario pide recuperar una entrada eliminada de otro propietario
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND` y la entrada sigue eliminada

### Requirement: Solo se puede deshacer la última eliminación
Al eliminar una entrada, cualquier otra entrada eliminada antes por el mismo propietario SHALL quedar eliminada
definitivamente: ya no se puede recuperar y `POST /api/entries/{id}/restore` sobre ella SHALL responder `404` con
`ENTRY_NOT_FOUND`. Eliminar entradas de un propietario MUST NOT afectar a las de otro.

#### Scenario: Eliminar otra entrada
- **WHEN** el propietario elimina la entrada A, después la entrada B, y pide recuperar A
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND`, y recuperar B responde `200`

#### Scenario: Otro propietario
- **WHEN** otro propietario tiene una entrada eliminada y el propietario autenticado elimina una suya
- **THEN** la entrada del otro propietario sigue pudiéndose recuperar

### Requirement: Las entradas eliminadas no aparecen ni cuentan
Mientras una entrada esté eliminada, el sistema MUST NOT devolverla ni contarla en ninguna respuesta: listado de
entradas, entradas de una clase y sus contadores, resumen de una clase (contadores, pendientes y etiquetas más usadas),
listado de clases y sus contadores, orden de uso de las etiquetas, detalle, pendientes y métricas. Editarla SHALL
responder `404` con `ENTRY_NOT_FOUND`.

#### Scenario: Entradas de su clase
- **WHEN** una clase tiene tres entradas, una pendiente, y se elimina la pendiente
- **THEN** `GET /api/class-sessions/{id}/entries` trae dos y el resumen de la clase cuenta dos entradas y ninguna
  pendiente

#### Scenario: Listado de clases
- **WHEN** se elimina una entrada de una clase finalizada
- **THEN** el listado de clases cuenta una entrada menos en esa clase

#### Scenario: Uso de etiquetas
- **WHEN** la única entrada con la etiqueta «Phrasal verbs» se elimina
- **THEN** `GET /api/tags` la ordena como una etiqueta sin usos

#### Scenario: Editar una entrada eliminada
- **WHEN** se pide `PATCH /api/entries/{id}` de una entrada eliminada
- **THEN** la respuesta es `404` con `ENTRY_NOT_FOUND`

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

### Requirement: Filtrar el listado por periodo
`GET /api/entries` SHALL aceptar los parámetros opcionales `occurredFrom` y `occurredTo` (fechas `AAAA-MM-DD`) y
`timeZone` (zona IANA). Con `occurredFrom`, solo MUST devolver las entradas cuyo `occurredAt` cae en ese día o
después, en esa zona; con `occurredTo`, las de ese día o antes, ambos días incluidos. Con una sola de las dos fechas,
el periodo MUST quedar abierto por el otro lado. `timeZone` MUST ser obligatorio si llega alguna fecha y se ignora si
no llega ninguna. MUST responder `400` con `code` `VALIDATION_ERROR` en Problem Details, y el campo en `errors`, si
`occurredTo` es anterior a `occurredFrom` (`occurredTo`), si falta o no es una zona válida (`timeZone`) o si una fecha
no es válida.

#### Scenario: Periodo cerrado
- **WHEN** hay entradas del 30 de septiembre a las 23:30, del 1 de octubre a las 00:10, del 31 de octubre a las 23:50 y
  del 1 de noviembre a las 00:05, hora de Madrid, y se pide `occurredFrom=2026-10-01&occurredTo=2026-10-31&timeZone=Europe/Madrid`
- **THEN** recibe `200` solo con las del 1 y el 31 de octubre, y `totalElements` `2`

#### Scenario: Mismo día
- **WHEN** se pide `occurredFrom=2026-10-13&occurredTo=2026-10-13` con `timeZone`
- **THEN** recibe las entradas del 13 de octubre en esa zona

#### Scenario: Solo desde
- **WHEN** se pide solo `occurredFrom=2026-10-01` con `timeZone`
- **THEN** recibe las entradas del 1 de octubre en adelante, sin límite posterior

#### Scenario: Solo hasta
- **WHEN** se pide solo `occurredTo=2026-10-31` con `timeZone`
- **THEN** recibe las entradas hasta el 31 de octubre incluido, sin límite anterior

#### Scenario: Hasta anterior a desde
- **WHEN** se pide `occurredFrom=2026-10-31&occurredTo=2026-10-01` con `timeZone`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR` y `occurredTo` en `errors`

#### Scenario: Fecha sin zona
- **WHEN** se pide `occurredFrom=2026-10-01` sin `timeZone`, o con `timeZone=Marte/Olympus`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR` y `timeZone` en `errors`

#### Scenario: Fecha no válida
- **WHEN** se pide `occurredFrom=2026-13-45` con `timeZone`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR`

### Requirement: Filtrar el listado por tipo
`GET /api/entries` SHALL aceptar el parámetro opcional `type` (`ERROR` o `IMPROVEMENT`) y, con él, devolver solo las
entradas de ese tipo. Sin él, MUST devolver los dos tipos. Otro valor MUST responder `400` con `code`
`VALIDATION_ERROR` en Problem Details.

#### Scenario: Solo mejoras
- **WHEN** el propietario tiene 3 errores y 2 mejoras y pide `type=IMPROVEMENT`
- **THEN** recibe las 2 mejoras y `totalElements` `2`

#### Scenario: Tipo no válido
- **WHEN** se pide `type=TYPO`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR`

### Requirement: Filtrar el listado por etiquetas
`GET /api/entries` SHALL aceptar el parámetro opcional y repetible `tagId` (hasta 50 ids) y el parámetro opcional
`untagged` (booleano). Con `tagId`, SHALL devolver las entradas que tengan **al menos una** de esas etiquetas, cada una
una sola vez. Con `untagged=true`, SHALL devolver las entradas que no tienen ninguna etiqueta; con los dos, las que
cumplen cualquiera de las dos condiciones («Sin etiqueta» es una opción más del filtro por etiquetas), cada una una sola
vez. `untagged=false` equivale a no enviarlo. Una entrada cuyas etiquetas están todas eliminadas MUST NOT contar como
entrada sin etiquetas. Un id que no corresponde a ninguna etiqueta del propietario MUST no coincidir con ninguna
entrada, sin error. Un id con formato no válido, más de 50 ids o un `untagged` que no es booleano MUST responder `400`
con `code` `VALIDATION_ERROR` en Problem Details.

#### Scenario: Cualquiera de las etiquetas
- **WHEN** hay una entrada con «Gramática», otra con «Tiempos verbales», otra con las dos y otra con «Preposiciones», y
  se pide `tagId=<Gramática>&tagId=<Tiempos verbales>`
- **THEN** recibe las tres primeras, la que tiene las dos una sola vez, y `totalElements` `3`

#### Scenario: Etiqueta inexistente
- **WHEN** se pide `tagId` con el id de una etiqueta eliminada o de otro propietario
- **THEN** recibe `200` sin entradas por esa etiqueta

#### Scenario: Demasiadas etiquetas
- **WHEN** se piden 51 `tagId`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR`

#### Scenario: Solo las entradas sin etiquetas
- **WHEN** hay dos entradas sin etiquetas y una con «Gramática», y se pide `untagged=true`
- **THEN** recibe las dos sin etiquetas y `totalElements` `2`

#### Scenario: Sin etiqueta junto a una etiqueta
- **WHEN** hay una entrada sin etiquetas, otra con «Gramática» y otra con «Preposiciones», y se pide
  `tagId=<Gramática>&untagged=true`
- **THEN** recibe la que no tiene etiquetas y la de «Gramática», y `totalElements` `2`

#### Scenario: Combinado con el periodo y el tipo
- **WHEN** se pide `untagged=true&type=ERROR&occurredFrom=2026-12-01&occurredTo=2026-12-10&timeZone=Europe/Madrid`
- **THEN** recibe solo los errores sin etiquetas apuntados del 1 al 10 de diciembre en Madrid

#### Scenario: Solo con etiquetas eliminadas
- **WHEN** una entrada solo tiene «Artículos», el propietario elimina «Artículos» y se pide `untagged=true`
- **THEN** esa entrada no aparece

#### Scenario: Valor no booleano
- **WHEN** se pide `untagged=quizas`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR` y un error en el campo `untagged`

### Requirement: Filtrar el listado por clase
`GET /api/entries` SHALL aceptar el parámetro opcional `classSession`: con el id de una clase devuelve solo las
entradas de esa clase; con `none`, solo las que no tienen clase. Un id que no corresponde a ninguna clase del
propietario MUST no coincidir con ninguna entrada, sin error. Otro valor MUST responder `400` con `code`
`VALIDATION_ERROR` y `classSession` en `errors`.

#### Scenario: Una clase
- **WHEN** hay entradas de una clase terminada, de la clase en curso y sin clase, y se pide el id de la terminada
- **THEN** recibe solo las de la clase terminada

#### Scenario: Sin clase
- **WHEN** se pide `classSession=none`
- **THEN** recibe solo las entradas sin clase

#### Scenario: Valor no válido
- **WHEN** se pide `classSession=ayer`
- **THEN** recibe `400` con `code` `VALIDATION_ERROR` y `classSession` en `errors`

### Requirement: Filtros combinados
Los filtros de periodo, tipo, etiquetas, clase y pendientes SHALL combinarse entre sí: una entrada MUST cumplir todos
los que lleguen. El orden (de la más reciente a la más antigua), la paginación y la forma de la respuesta MUST ser los
del listado sin filtros, y `totalElements` y `totalPages` MUST contar solo las entradas que cumplen todos los filtros.
Las entradas de otro propietario y las eliminadas MUST quedar fuera con cualquier combinación.

#### Scenario: Varios filtros a la vez
- **WHEN** se pide `type=ERROR&tagId=<Gramática>&pending=true&occurredFrom=2026-10-01&timeZone=Europe/Madrid`
- **THEN** recibe solo los errores pendientes con «Gramática» desde el 1 de octubre, de la más reciente a la más antigua

#### Scenario: Filtrados por páginas
- **WHEN** 45 entradas cumplen los filtros y se piden las páginas 0, 1 y 2 con `size=20`
- **THEN** entre las tres traen las 45 sin repetir ninguna, con `totalElements` `45` y `totalPages` `3`

#### Scenario: Sin resultados
- **WHEN** ninguna entrada cumple los filtros
- **THEN** recibe `200` con `items` vacío, `totalElements` `0` y `totalPages` `0`

#### Scenario: Solo las suyas
- **WHEN** otro propietario tiene entradas que cumplirían los filtros
- **THEN** no aparecen ni cuentan en `totalElements`

#### Scenario: Sin filtros
- **WHEN** se pide `GET /api/entries` sin ningún filtro
- **THEN** la respuesta es la del listado de todas las entradas

### Requirement: Buscar entradas por texto
`GET /api/entries` SHALL aceptar el parámetro opcional `q` y, cuando llega, devolver solo las entradas del propietario
autenticado en las que la búsqueda coincide con alguno de estos textos: la frase original (`originalText`), la forma
correcta (`correctedText`), la explicación (`explanation`), el nombre de alguna de sus etiquetas o el título de su
clase. Cada entrada SHALL salir una sola vez aunque coincida en varios sitios o en varias etiquetas. La búsqueda MUST
combinarse (Y) con el resto de parámetros del listado (`pending` y los filtros de periodo, tipo, etiquetas y clase), y
`totalElements` y `totalPages` SHALL contar solo las entradas que cumplen todo. El orden y la paginación SHALL ser los
del listado sin búsqueda.

#### Scenario: Coincide en la frase original, la forma correcta o la explicación
- **WHEN** el propietario tiene una entrada con `originalText` «It is expected that the guys will come.», otra con
  `correctedText` «The bridge was built in 1990.» y otra con la explicación «Con «since» la acción sigue hasta hoy.»,
  y pide `q` `expected`, `built` y `since`
- **THEN** cada búsqueda devuelve la entrada correspondiente y no las demás

#### Scenario: Coincide en el nombre de una etiqueta
- **WHEN** una entrada tiene la etiqueta «Preposiciones» y ningún texto con «prepo», y el propietario pide `q` `prepo`
- **THEN** la entrada sale en `items`

#### Scenario: Coincide en el título de la clase
- **WHEN** dos entradas son de la clase «Clase con Sarah», otra de una clase sin título y otra sin clase, y el
  propietario pide `q` `sarah`
- **THEN** `items` trae solo las dos entradas de «Clase con Sarah» y `totalElements` es `2`

#### Scenario: Sin duplicados
- **WHEN** una entrada coincide en su frase original, en dos de sus etiquetas y en su clase
- **THEN** sale una sola vez en `items` y `totalElements` la cuenta una vez

#### Scenario: Combinada con los filtros
- **WHEN** el propietario pide `q` `expected` y `pending` `true`, y solo una de las tres entradas que contienen
  «expected» está pendiente
- **THEN** `items` trae solo esa entrada y `totalElements` es `1`

#### Scenario: Orden por fecha
- **WHEN** varias entradas coinciden con la búsqueda, unas exactamente y otras con un error de escritura
- **THEN** salen ordenadas por `occurredAt`, `createdAt` e `id` descendentes, como sin búsqueda

#### Scenario: Sin coincidencias
- **WHEN** ninguna entrada coincide con `q` `phrasal verb`
- **THEN** la respuesta es `200` con `items` vacío, `totalElements` `0` y `highlights` vacío

#### Scenario: Solo entradas del propietario
- **WHEN** otro propietario tiene una entrada, una etiqueta y una clase que coinciden con la búsqueda
- **THEN** ninguna de sus entradas sale en `items` ni cuenta en `totalElements`

### Requirement: Sin distinguir mayúsculas ni tildes
La comparación SHALL ignorar mayúsculas y tildes (y demás marcas diacríticas) tanto en la búsqueda como en los textos.

#### Scenario: Mayúsculas
- **WHEN** una entrada tiene la etiqueta «Gramática» y el propietario pide `q` `GRAMATICA`
- **THEN** la entrada sale en `items`

#### Scenario: Tildes en el texto o en la búsqueda
- **WHEN** una entrada tiene la explicación «Suena más natural con la pasiva» y el propietario pide `q` `mas natural` y
  después `pasívá`
- **THEN** las dos búsquedas devuelven la entrada

### Requirement: Tolerancia moderada a errores de escritura
Una entrada SHALL coincidir si algún campo contiene la búsqueda tal cual o si cada palabra de la búsqueda encaja con
alguna palabra de ese mismo campo. Una palabra buscada SHALL encajar con una palabra del texto si esta empieza por
ella; además, si la palabra buscada tiene 5 letras o más, SHALL encajar con una palabra (o con su comienzo de la misma
longitud) que se diferencie en un error como mucho, o en dos errores como mucho si tiene 8 letras o más. Un error es
una letra cambiada, de más o de menos, o dos letras seguidas intercambiadas. Las palabras buscadas de menos de 5 letras
MUST NOT tolerar errores.

#### Scenario: Letras intercambiadas
- **WHEN** una entrada tiene la forma correcta «I will receive it tomorrow.» y el propietario pide `q` `recieve`
- **THEN** la entrada sale en `items`

#### Scenario: Letra de menos
- **WHEN** una entrada tiene «She explained the problem to me.» y el propietario pide `q` `explaned`, y otra tiene
  «The guys are expected to come.» y pide `q` `expectd`
- **THEN** cada búsqueda devuelve su entrada

#### Scenario: Palabra empezada
- **WHEN** una entrada tiene la forma correcta «The guys are expected to come.» y el propietario pide `q` `expec`
- **THEN** la entrada sale en `items`

#### Scenario: Expresión con un error
- **WHEN** una entrada tiene la forma correcta «The guys are expected to come.» y el propietario pide `q`
  `expectd to come`
- **THEN** la entrada sale en `items`

#### Scenario: Palabras cortas sin tolerancia
- **WHEN** una entrada tiene la frase «The cat is black.» y ninguna contiene «car», y el propietario pide `q` `car`
- **THEN** la respuesta no trae esa entrada

#### Scenario: Dos errores en una palabra larga
- **WHEN** una entrada tiene «She explained the problem to me.» y el propietario pide `q` `exsplaind` (9 letras, una
  de más y una de menos)
- **THEN** la entrada sale en `items`

#### Scenario: Demasiados errores
- **WHEN** una entrada tiene «I will receive it tomorrow.» y el propietario pide `q` `reseeve` (7 letras, dos letras
  cambiadas)
- **THEN** la respuesta no trae esa entrada

#### Scenario: Palabras repartidas entre campos
- **WHEN** una entrada tiene «phrasal» solo en la explicación y «verb» solo en la frase original, y ningún campo
  contiene «phrasal verb»
- **THEN** la búsqueda `q` `phrasal verb` no la devuelve

### Requirement: Tramos que coinciden
Cuando llega `q`, la respuesta SHALL incluir `highlights` con un elemento por cada entrada de `items`: su `entryId` y
los tramos que coinciden en `originalText`, `correctedText` y `explanation`, y en `tags` uno por cada etiqueta cuyo
nombre coincide, con su `tagId` y sus tramos. Cada tramo SHALL ser `{ start, end }`, con `start` incluido y `end`
excluido, en unidades UTF-16 sobre el texto tal como se devuelve en la entrada. Si el campo contiene la búsqueda tal
cual, los tramos SHALL ser cada aparición de la búsqueda; si coincide por palabras, SHALL ser cada palabra completa del
texto que encaja. Un campo que no coincide SHALL llevar la lista vacía. Sin `q`, la respuesta MUST NOT incluir
`highlights`.

#### Scenario: Tramo exacto
- **WHEN** una entrada tiene `originalText` «It is expected that the guys will come.» y el propietario pide `q`
  `EXPECTED`
- **THEN** su elemento de `highlights` trae en `originalText` el tramo `{ start: 6, end: 14 }`

#### Scenario: Tramo de una palabra con error
- **WHEN** una entrada tiene `correctedText` «The guys are expected to come.» y la explicación «sujeto + «be expected
  to»», y el propietario pide `q` `expectd`
- **THEN** su elemento trae la palabra completa «expected» en `correctedText` y en `explanation`

#### Scenario: Tramo con tildes
- **WHEN** una entrada tiene la explicación «Suena más natural» y el propietario pide `q` `mas`
- **THEN** el tramo de `explanation` cubre «más» en el texto original

#### Scenario: Tramo en una etiqueta
- **WHEN** una entrada tiene las etiquetas «Gramática» y «Preposiciones» y el propietario pide `q` `prepo`
- **THEN** su elemento trae en `tags` solo la etiqueta «Preposiciones» con el tramo `{ start: 0, end: 5 }`

#### Scenario: Solo coincide la clase
- **WHEN** una entrada sale solo porque su clase se llama «Clase con Sarah» y el propietario pidió `q` `sarah`
- **THEN** su elemento trae `originalText`, `correctedText`, `explanation` y `tags` vacíos

#### Scenario: Sin búsqueda
- **WHEN** el propietario pide `GET /api/entries` sin `q`
- **THEN** la respuesta no trae `highlights`

### Requirement: Validar la búsqueda
El sistema SHALL quitar los espacios de los extremos de `q` y unir los espacios seguidos en uno. Si el resultado tiene
menos de 2 o más de 100 caracteres, MUST responder `400` con el código `VALIDATION_ERROR` y el campo `q` en `errors`.

#### Scenario: Demasiado corta
- **WHEN** se pide el listado con `q` `a` o con `q` `  a  `
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el campo `q`

#### Scenario: Demasiado larga
- **WHEN** se pide el listado con un `q` de 101 caracteres
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el campo `q`

#### Scenario: Espacios de sobra
- **WHEN** se pide el listado con `q` `  expected   to  `
- **THEN** la búsqueda es «expected to»

### Requirement: Consultar una entrada
El sistema SHALL devolver en `GET /api/entries/{id}`, con una sesión válida, la entrada del propietario autenticado con
`200` y el cuerpo `{ entry, classSession, review }`. `entry` SHALL tener la misma forma y los mismos valores que la entrada
que devuelven el registro, la edición y el listado: `id`, `originalText`, `correctedText`, `explanation` (`null` si no
tiene), `pending`, `tags` (ordenadas por nombre), `classSessionId`, `occurredAt`, `createdAt` y `updatedAt`. La
explicación SHALL llegar completa, sin recortar. La consulta MUST NOT cambiar la entrada.

`review` SHALL ser el estado de repaso de la entrada, con la forma que define la capacidad `practice` (`level`, `mastered`,
`dueAt`, `masteredAt`, `correctAnswers` y `wrongAnswers`), o `null` si la entrada es nueva: no se ha respondido nunca, o no
desde la última vez que se editó su frase original o la corregida.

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

#### Scenario: Entrada repasada
- **WHEN** se pide una entrada del nivel 1 que se ha acertado 4 veces y fallado 5
- **THEN** `review` trae `level` 1, `mastered` `false`, `dueAt` un día después de su última respuesta, `masteredAt` `null`,
  `correctAnswers` 4 y `wrongAnswers` 5

#### Scenario: Entrada nueva
- **WHEN** se pide una entrada que no se ha respondido en ningún repaso
- **THEN** `review` es `null`

#### Scenario: Frase editada
- **WHEN** se edita la frase original de una entrada ya repasada y se vuelve a pedir
- **THEN** `review` es `null`

#### Scenario: Explicación editada
- **WHEN** se edita solo la explicación de una entrada ya repasada y se vuelve a pedir
- **THEN** `review` no cambia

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

### Requirement: Tipo de una entrada
Cada entrada SHALL tener un tipo (`type`): `ERROR` si lo que se dijo estaba mal o `IMPROVEMENT` si era correcto pero
mejorable. Toda respuesta que devuelve una entrada (alta, edición, entradas de una clase y cualquier otra que use el
esquema `Entry`) SHALL incluir `type`. Las dos clases de entrada SHALL tener los mismos campos, los mismos límites y la
misma regla de `pending`. Las entradas registradas antes de que existiera el tipo SHALL ser `ERROR`.

#### Scenario: La respuesta lleva el tipo
- **WHEN** se registra o se edita una entrada, o se consultan las entradas de una clase
- **THEN** cada entrada de la respuesta trae `type` `ERROR` o `IMPROVEMENT`

#### Scenario: Entradas anteriores al tipo
- **WHEN** se consultan entradas que se registraron antes de este cambio
- **THEN** su `type` es `ERROR`

#### Scenario: Una mejora puede quedar pendiente
- **WHEN** se registra una entrada con `type` `IMPROVEMENT` y sin explicación
- **THEN** la respuesta es `201` con `pending` `true`, como un error

### Requirement: Registrar el tipo
El sistema SHALL aceptar en `POST /api/entries` un `type` opcional. Ausente o `null`, la entrada SHALL registrarse como
`ERROR`. Con `IMPROVEMENT`, SHALL registrarse como mejora, con las mismas validaciones que un error (`originalText` y
`correctedText` obligatorios). Un valor que no sea `ERROR` ni `IMPROVEMENT` SHALL responder `400` en Problem Details con
`code` `VALIDATION_ERROR` y un error con `field` `type`, sin crear nada.

#### Scenario: Registrar una mejora
- **WHEN** se envía `POST /api/entries` con `originalText` «It is expected that the guys will come this afternoon»,
  `correctedText` «The guys are expected to come this afternoon» y `type` `IMPROVEMENT`
- **THEN** la respuesta es `201` con esas frases y `type` `IMPROVEMENT`

#### Scenario: Sin tipo es un error
- **WHEN** se envía `POST /api/entries` sin `type`
- **THEN** la respuesta es `201` con `type` `ERROR`

#### Scenario: Tipo desconocido
- **WHEN** se envía `POST /api/entries` con `type` `TYPO`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `type`
- **AND** no se crea ninguna entrada

#### Scenario: Mejora sin forma mejorada
- **WHEN** se envía `type` `IMPROVEMENT` con `correctedText` en blanco
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error con `field` `correctedText`

### Requirement: El tipo cuenta en los reintentos del alta
El tipo SHALL formar parte del contenido con el que se reconoce un reintento de `POST /api/entries`: no enviar `type` y
enviar `ERROR` SHALL contar como el mismo contenido. Repetir una clave con el mismo contenido y el mismo tipo SHALL
responder `200` con la entrada registrada entonces; repetirla con otro tipo SHALL responder `409` con `code`
`IDEMPOTENCY_KEY_REUSED`, sin crear ni modificar nada. Los reintentos de entradas registradas antes de que existiera el
tipo, sin `type`, SHALL seguir reconociéndose.

#### Scenario: Reintento de una mejora
- **WHEN** se repite `POST /api/entries` con la misma clave, las mismas frases y `type` `IMPROVEMENT`
- **THEN** la respuesta es `200` con el mismo `id`

#### Scenario: Misma clave con otro tipo
- **WHEN** se repite una clave registrada como `ERROR` con las mismas frases y `type` `IMPROVEMENT`
- **THEN** la respuesta es `409` con `code` `IDEMPOTENCY_KEY_REUSED` y la entrada sigue siendo `ERROR`

#### Scenario: Error explícito o implícito
- **WHEN** una entrada se registró sin `type` y se repite su clave con las mismas frases y `type` `ERROR`
- **THEN** la respuesta es `200` con el mismo `id`

### Requirement: Cambiar el tipo al editar
El sistema SHALL aceptar en `PATCH /api/entries/{id}` un `type` opcional. Ausente o `null`, SHALL conservar el tipo de
la entrada; con `ERROR` o `IMPROVEMENT`, SHALL cambiarlo, y SHALL actualizar `updatedAt` solo si el tipo (u otro campo)
cambia de verdad. Cambiar el tipo SHALL estar permitido también mientras hay una clase en curso y MUST NOT cambiar la
clase, la fecha ni el resto de campos de la entrada. Un valor desconocido SHALL responder `400` con `code`
`VALIDATION_ERROR` y `field` `type`, sin cambiar nada.

#### Scenario: De error a mejora
- **WHEN** se envía `PATCH /api/entries/{id}` de un error propio solo con `type` `IMPROVEMENT`
- **THEN** la respuesta es `200` con `type` `IMPROVEMENT`, las mismas frases y un `updatedAt` posterior

#### Scenario: Mismo tipo
- **WHEN** se envía `type` igual al que ya tiene la entrada
- **THEN** la respuesta es `200` y `updatedAt` no cambia

#### Scenario: Sin tipo conserva el tipo
- **WHEN** se edita solo `correctedText` de una mejora
- **THEN** la entrada sigue siendo `IMPROVEMENT`

#### Scenario: Cambiar el tipo durante una clase en curso
- **WHEN** hay una clase en curso y se cambia el `type` de una de sus entradas
- **THEN** la respuesta es `200` con el tipo nuevo y la entrada sigue en esa clase

### Requirement: Elegir la clase al registrar sin clase en curso
Cuando el propietario autenticado no tiene ninguna clase en curso, el sistema SHALL asociar la entrada nueva a la clase
que indique `classSession.id`, si es una clase suya, o dejarla sin clase si `classSession.id` es `null`. Si la clase no
existe o es de otro propietario, SHALL responder `404` en Problem Details con `code` `CLASS_SESSION_NOT_FOUND`, sin
distinguir los dos casos, y MUST NOT registrar la entrada. Un `classSession` sin la propiedad `id`, o con un `id` que no
es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR`.

#### Scenario: Entrada de una clase pasada
- **WHEN** el propietario no tiene clase en curso y registra una entrada con `classSession.id` igual al `id` de
  «Clase del jue 8 oct», ya finalizada
- **THEN** la respuesta es `201` con `classSessionId` igual al `id` de esa clase
- **AND** `GET /api/class-sessions/{id}/entries` de esa clase la incluye

#### Scenario: Sin clase de forma explícita
- **WHEN** el propietario no tiene clase en curso y registra una entrada con `classSession.id` `null`
- **THEN** la respuesta es `201` con `classSessionId` `null`

#### Scenario: Clase de otro propietario
- **WHEN** el propietario registra una entrada con `classSession.id` igual al `id` de una clase de otro propietario
- **THEN** la respuesta es `404` con `code` `CLASS_SESSION_NOT_FOUND` y no se registra ninguna entrada

#### Scenario: Clase inexistente
- **WHEN** el propietario registra una entrada con un `classSession.id` que no corresponde a ninguna clase
- **THEN** la respuesta es `404` con `code` `CLASS_SESSION_NOT_FOUND`

#### Scenario: Asignación mal formada
- **WHEN** el propietario registra una entrada con `classSession` igual a `{}` o con `classSession.id` igual a `abc`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

### Requirement: La fecha de la entrada es la de cuando se apunta
El sistema SHALL poner `occurredAt` al momento en que registra la entrada, también cuando la entrada se asigna a una
clase ya finalizada, aunque ese momento sea posterior a la hora de fin de la clase. Cambiar la clase de una entrada
MUST NOT cambiar su `occurredAt` ni su `createdAt`. La petición MUST NOT permitir indicar la fecha.

#### Scenario: Entrada asignada a una clase que ya terminó
- **WHEN** a las 21:15 el propietario, sin clase en curso, registra una entrada en una clase que terminó a las 19:05
  del mismo día
- **THEN** la respuesta es `201` con `occurredAt` a las 21:15 y `classSessionId` igual al `id` de esa clase

#### Scenario: Mover una entrada no cambia su fecha
- **WHEN** el propietario cambia la clase de una entrada registrada el mar 13 oct a las 18:14
- **THEN** la respuesta conserva `occurredAt` y `createdAt`, y `updatedAt` pasa al momento del cambio

### Requirement: Cambiar o quitar la clase de una entrada
`PATCH /api/entries/{id}` SHALL admitir `classSession`: con `classSession.id` igual al `id` de una clase del propietario
autenticado, la entrada SHALL pasar a esa clase; con `classSession.id` `null`, SHALL quedar sin clase; sin
`classSession`, su clase SHALL NOT cambiar. La respuesta `200` SHALL traer `classSessionId` con la clase resultante. Si
la clase indicada no existe o es de otro propietario, SHALL responder `404` con `code` `CLASS_SESSION_NOT_FOUND` y MUST
NOT cambiar nada de la entrada, tampoco los demás campos de la petición. Indicar la clase que la entrada ya tiene no es
un cambio: no mueve `updatedAt`. Tras moverla, la entrada SHALL aparecer en las entradas de la clase de destino y MUST
NOT aparecer en las de la clase anterior.

#### Scenario: Mover a otra clase
- **WHEN** el propietario, sin clase en curso, envía `PATCH /api/entries/{id}` con `classSession.id` igual al `id` de
  «Clase del jue 8 oct» para una entrada de «Clase con Sarah»
- **THEN** la respuesta es `200` con `classSessionId` igual al `id` de «Clase del jue 8 oct»
- **AND** `GET /api/class-sessions/{id}/entries` de «Clase del jue 8 oct» la incluye y el de «Clase con Sarah» ya no

#### Scenario: Quitar la clase
- **WHEN** el propietario, sin clase en curso, envía `PATCH /api/entries/{id}` con `classSession.id` `null` para una
  entrada de una clase
- **THEN** la respuesta es `200` con `classSessionId` `null` y la entrada ya no aparece en esa clase

#### Scenario: Asignar una clase a una entrada sin clase
- **WHEN** el propietario, sin clase en curso, envía `PATCH /api/entries/{id}` con `classSession.id` de una clase suya
  para una entrada sin clase
- **THEN** la respuesta es `200` con `classSessionId` igual al `id` de esa clase

#### Scenario: Editar sin tocar la clase
- **WHEN** el propietario envía `PATCH /api/entries/{id}` solo con `explanation`
- **THEN** la respuesta es `200` y `classSessionId` es el mismo que antes

#### Scenario: La misma clase que ya tiene
- **WHEN** el propietario envía `PATCH /api/entries/{id}` con `classSession.id` igual al `classSessionId` actual
- **THEN** la respuesta es `200` con la entrada sin cambios y el mismo `updatedAt`

#### Scenario: Clase de destino de otro propietario
- **WHEN** el propietario envía `PATCH /api/entries/{id}` con `explanation` y `classSession.id` de una clase de otro
  propietario
- **THEN** la respuesta es `404` con `code` `CLASS_SESSION_NOT_FOUND`
- **AND** la entrada conserva su clase y su explicación

### Requirement: No se cambia la clase de ninguna entrada con una clase en curso
Mientras el propietario autenticado tenga una clase en curso, el sistema MUST NOT cambiar la clase de ninguna de sus
entradas, tampoco para moverla a la clase en curso ni para sacarla de ella. Un `PATCH /api/entries/{id}` con
`classSession` distinto de la clase actual de la entrada SHALL responder `409` en Problem Details con `code`
`CLASS_SESSION_ALREADY_ACTIVE` y la clase en curso en `details.activeSession`, y MUST NOT cambiar nada de la entrada. El
resto de los campos se SHALL poder editar igual con una clase en curso. La comprobación SHALL hacerse con el estado
real del servidor, también si una clase empieza a la vez que se cambia la clase de una entrada.

#### Scenario: Mover una entrada mientras hay clase en curso
- **WHEN** el propietario tiene una clase en curso y envía `PATCH /api/entries/{id}` con `classSession.id` de otra
  clase suya
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE` y `details.activeSession` igual a la clase en
  curso
- **AND** la entrada conserva su clase

#### Scenario: Sacar una entrada de la clase en curso
- **WHEN** el propietario tiene una clase en curso y envía `PATCH /api/entries/{id}` con `classSession.id` `null` para
  una entrada de esa clase
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE`

#### Scenario: Meter una entrada en la clase en curso
- **WHEN** el propietario tiene una clase en curso y envía `PATCH /api/entries/{id}` con `classSession.id` de la clase
  en curso para una entrada sin clase
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE`

#### Scenario: Editar el texto con una clase en curso
- **WHEN** el propietario tiene una clase en curso y envía `PATCH /api/entries/{id}` con `explanation` y sin
  `classSession`
- **THEN** la respuesta es `200` con la explicación nueva y la misma clase

#### Scenario: Empezar una clase y mover una entrada a la vez
- **WHEN** el propietario empieza una clase y, a la vez, mueve una entrada a otra clase
- **THEN** o la entrada se movió antes de que empezara la clase, o la respuesta del `PATCH` es `409`
  `CLASS_SESSION_ALREADY_ACTIVE` y la entrada conserva su clase

### Requirement: La clase elegida forma parte del alta idempotente
El sistema SHALL tener en cuenta la clase indicada en `classSession` al comparar un reintento de `POST /api/entries`
con la misma `Idempotency-Key`: la misma clave con el mismo contenido y la misma `classSession` (o sin ella las dos
veces) SHALL responder `200` con la entrada ya registrada; con otra `classSession`, SHALL responder `409` con `code`
`IDEMPOTENCY_KEY_REUSED`. Un alta sin `classSession` SHALL compararse igual que antes de este cambio. El reintento SHALL
devolver la entrada original aunque entretanto haya empezado o terminado una clase, sin volver a comprobar la regla de
la clase en curso.

#### Scenario: Reintento con la misma clase
- **WHEN** el propietario registra una entrada en una clase pasada y repite el `POST` con la misma clave, el mismo
  contenido y la misma `classSession`
- **THEN** la respuesta es `200` con la misma entrada y queda una sola entrada

#### Scenario: Misma clave con otra clase
- **WHEN** el propietario repite un alta con la misma clave y el mismo contenido pero otra `classSession`
- **THEN** la respuesta es `409` con `code` `IDEMPOTENCY_KEY_REUSED`

#### Scenario: Reintento después de que empiece una clase
- **WHEN** el propietario registra una entrada en una clase pasada, después empieza una clase y repite el `POST` con la
  misma clave y el mismo contenido
- **THEN** la respuesta es `200` con la entrada original en la clase pasada

### Requirement: Etiquetas al registrar una entrada
El sistema SHALL aceptar en `POST /api/entries` la lista opcional `tagIds` con los identificadores de una o varias
etiquetas del propietario, y SHALL guardar la entrada con esas etiquetas. Sin `tagIds`, con `null` o con una lista
vacía, la entrada SHALL quedar sin etiquetas. Un identificador repetido SHALL contar una vez. Si alguno no es de una
etiqueta no eliminada del propietario (no existe, es de otro propietario o está eliminada), el sistema SHALL responder
`404` en Problem Details con `code` `TAG_NOT_FOUND` y la lista de los que faltan en `details.tagIds`, y MUST NOT crear
la entrada.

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

#### Scenario: Etiqueta eliminada
- **WHEN** se registra una entrada con el `id` de una etiqueta que el propietario eliminó
- **THEN** la respuesta es `404` con `code` `TAG_NOT_FOUND` y `details.tagIds` con ese `id`
- **AND** no se crea ninguna entrada

### Requirement: Etiquetas al editar una entrada
El sistema SHALL aceptar en `PATCH /api/entries/{id}` el campo opcional `tagIds`. Ausente o con `null`, SHALL
conservar las etiquetas de la entrada; con una lista vacía, SHALL quitarlas todas; con una lista, SHALL dejar la
entrada exactamente con esas etiquetas. Una etiqueta eliminada que la entrada ya tenía SHALL poder mantenerse o
quitarse, pero una eliminada que la entrada no tenía MUST NOT poder añadirse. Si alguna no es de una etiqueta del
propietario, o es una eliminada que la entrada no tenía, SHALL responder `404` en Problem Details con `code`
`TAG_NOT_FOUND` y `details.tagIds`, y MUST NOT cambiar nada de la entrada, tampoco los demás campos enviados. Si la
entrada no existe o es de otro propietario, SHALL responder `404` con `code` `ENTRY_NOT_FOUND`, como sin etiquetas.
`updatedAt` SHALL cambiar cuando cambia el conjunto de etiquetas, y MUST NOT cambiar si se envían las mismas
etiquetas, aunque sea en otro orden.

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

#### Scenario: Mantener una eliminada que ya tenía
- **WHEN** una entrada tiene Gramática y Artículos, el propietario elimina Artículos y envía `tagIds` con Gramática,
  Artículos y Preposiciones
- **THEN** la respuesta es `200` con `tags` Artículos, Gramática y Preposiciones

#### Scenario: Quitar una eliminada
- **WHEN** a esa entrada se le envía `tagIds` solo con Gramática
- **THEN** la respuesta es `200` con `tags` Gramática

#### Scenario: Añadir una eliminada que no tenía
- **WHEN** el propietario elimina Artículos y envía a una entrada sin Artículos `tagIds` con Artículos
- **THEN** la respuesta es `404` con `code` `TAG_NOT_FOUND` y `details.tagIds` con el `id` de Artículos
- **AND** la entrada no cambia

### Requirement: Etiquetas de la entrada en las respuestas
Toda respuesta que devuelve una entrada SHALL incluir `tags`: la lista de sus etiquetas, cada una con `id` y
`name`, en orden alfabético en español sin distinguir mayúsculas ni tildes, y vacía si la entrada no tiene ninguna.
Las etiquetas eliminadas que tenga la entrada SHALL incluirse igual que las demás, sin ninguna marca.

#### Scenario: Orden de las etiquetas de una entrada
- **WHEN** se registra una entrada con Vocabulario, Artículos y Gramática
- **THEN** `tags` trae Artículos, Gramática y Vocabulario, en ese orden, cada una con su `id` y `name`

#### Scenario: Entrada editada
- **WHEN** se edita la explicación de una entrada con Preposiciones
- **THEN** la respuesta `200` trae `tags` con Preposiciones

#### Scenario: Entrada con una etiqueta eliminada
- **WHEN** el propietario elimina Artículos y pide el listado de entradas
- **THEN** las entradas que tenían Artículos la siguen trayendo en `tags`, con su `id` y `name`
