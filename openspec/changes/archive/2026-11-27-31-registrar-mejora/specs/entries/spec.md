## ADDED Requirements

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
