## MODIFIED Requirements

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

## ADDED Requirements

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
