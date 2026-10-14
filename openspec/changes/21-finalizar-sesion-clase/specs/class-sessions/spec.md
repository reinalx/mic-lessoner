## ADDED Requirements

### Requirement: Finalizar una clase
El sistema SHALL finalizar una clase en curso del propietario autenticado cuando recibe
`POST /api/class-sessions/{id}/finish`, sin cuerpo, y SHALL responder `200` con la clase finalizada, con la misma forma
que la respuesta de una clase. La hora de fin SHALL ser la del servidor en el momento de procesar la petición, también
si la clase lleva muchas horas en curso; el cliente MUST NOT poder indicarla. Una clase sin entradas SHALL poder
finalizarse igual. Tras finalizarla, el propietario SHALL quedar sin clase en curso.

#### Scenario: Finalizar la clase en curso
- **WHEN** el propietario tiene en curso «Clase con Sarah», empezada a las 18:00, y envía
  `POST /api/class-sessions/{id}/finish` a las 19:05
- **THEN** la respuesta es `200` con `id`, `title` «Clase con Sarah», `note`, `startedAt` de las 18:00 y `endedAt` de
  las 19:05
- **AND** `GET /api/class-sessions/active` responde `204`

#### Scenario: Clase que se quedó abierta
- **WHEN** el propietario finaliza a las 18:30 una clase que empezó a las 15:10
- **THEN** la clase queda con `endedAt` de las 18:30

#### Scenario: Clase sin entradas
- **WHEN** el propietario finaliza una clase en la que no ha registrado ninguna entrada
- **THEN** la respuesta es `200` con la clase finalizada

#### Scenario: Empezar otra después
- **WHEN** el propietario finaliza su clase en curso y después envía `POST /api/class-sessions` sin `finishActive`
- **THEN** la respuesta es `201` con la clase nueva

### Requirement: Una clase solo se finaliza una vez
Si la clase ya tiene hora de fin, el sistema SHALL responder `409` en Problem Details con `code`
`CLASS_SESSION_ALREADY_FINISHED` y MUST NOT cambiar su hora de fin.

#### Scenario: Ya finalizada
- **WHEN** el propietario envía `POST /api/class-sessions/{id}/finish` de una clase que terminó a las 19:05
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_FINISHED`
- **AND** la clase sigue con `endedAt` de las 19:05

#### Scenario: Dos peticiones a la vez
- **WHEN** el propietario envía a la vez dos `POST /api/class-sessions/{id}/finish` de su clase en curso
- **THEN** una responde `200` y la otra `409` con `code` `CLASS_SESSION_ALREADY_FINISHED`

### Requirement: Ninguna entrada queda fuera del horario al finalizar
Finalizar una clase y registrar una entrada a la vez MUST NOT dejar una entrada asociada a esa clase con `occurredAt`
posterior a su hora de fin. Una entrada que se registra después de finalizar SHALL quedar sin clase.

#### Scenario: Finalizar y registrar a la vez
- **WHEN** el propietario finaliza su clase en curso y, a la vez, registra una entrada
- **THEN** la entrada queda en esa clase con `occurredAt` no posterior a su `endedAt`, o sin clase (`classSessionId`
  `null`)

### Requirement: Resumen de una clase
El sistema SHALL devolver en `GET /api/class-sessions/{id}/summary` el resumen de una clase del propietario, esté
finalizada o en curso, con `200` y:
- `session`: la clase, con la misma forma que la respuesta de una clase;
- `durationMinutes`: los minutos entre la hora de inicio y la de fin, contados entre los minutos de reloj que se
  muestran (18:00 → 19:05 son `65`), o `null` mientras la clase está en curso;
- `entryCount`, `errorCount` e `improvementCount`: el número de entradas de la clase y cuántas son errores y mejoras,
  con el mismo criterio que la consulta de las entradas de la clase (mientras las entradas no tengan tipo, toda
  entrada cuenta como error);
- `pendingCount`: cuántas de sus entradas están pendientes de completar, con la misma regla que el campo `pending` de
  cada entrada;
- `topTags`: las etiquetas más repetidas en las entradas de la clase, hasta 3, cada una con `tag` (`id`, `name` y
  `color`) y `count`, el número de entradas de la clase que la tienen.

#### Scenario: Resumen de una clase finalizada
- **WHEN** una clase de 18:00 a 19:05 tiene 6 entradas, 2 de ellas pendientes, y el propietario pide su resumen
- **THEN** la respuesta es `200` con la clase, `durationMinutes` `65`, `entryCount` `6`, `errorCount` `6`,
  `improvementCount` `0` y `pendingCount` `2`

#### Scenario: Duración por minutos de reloj
- **WHEN** una clase empezó a las 18:00:40 y terminó a las 19:05:10
- **THEN** `durationMinutes` es `65`

#### Scenario: Clase en curso
- **WHEN** el propietario pide el resumen de su clase en curso
- **THEN** la respuesta es `200` con `session.endedAt` `null` y `durationMinutes` `null`

#### Scenario: Los pendientes siguen a las entradas
- **WHEN** el propietario completa la explicación y las etiquetas de una de las 2 entradas pendientes de la clase y
  vuelve a pedir el resumen
- **THEN** `pendingCount` es `1`

### Requirement: Etiquetas más repetidas de una clase
`topTags` SHALL ordenar las etiquetas por el número de entradas de la clase que las tienen, de más a menos, y a igual
número, por nombre en orden alfabético en español sin distinguir mayúsculas ni tildes, como el listado de etiquetas.
SHALL incluir solo etiquetas que aparezcan en alguna entrada de la clase y como mucho 3.

#### Scenario: Tres etiquetas con empate
- **WHEN** en una clase Gramática aparece en 2 entradas y Traducción literal, Preposiciones y Vocabulario en 1 cada una
- **THEN** `topTags` trae Gramática con `count` `2`, Preposiciones con `1` y Traducción literal con `1`, en ese orden

#### Scenario: Menos de tres etiquetas
- **WHEN** las entradas de la clase solo usan Preposiciones
- **THEN** `topTags` trae solo Preposiciones

#### Scenario: Entradas sin etiquetas
- **WHEN** ninguna entrada de la clase tiene etiquetas
- **THEN** `topTags` es una lista vacía

### Requirement: Clase sin entradas
Una clase sin entradas SHALL ser válida: su resumen SHALL tener `entryCount`, `errorCount`, `improvementCount` y
`pendingCount` a `0` y `topTags` vacía, de modo que cuente como una clase sin errores.

#### Scenario: Resumen de una clase sin entradas
- **WHEN** el propietario finaliza una clase sin entradas y pide su resumen
- **THEN** la respuesta es `200` con los cuatro contadores a `0` y `topTags` vacía

### Requirement: Finalizar y resumir solo clases propias
El sistema SHALL filtrar por el propietario autenticado al finalizar y al resumir. Si la clase no existe o es de otro
propietario, SHALL responder `404` en Problem Details con `code` `RESOURCE_NOT_FOUND`, sin distinguir los dos casos, y
MUST NOT modificarla. Si el `id` no es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR`. Sin sesión válida,
SHALL responder `401`, y `POST /api/class-sessions/{id}/finish` sin token CSRF SHALL responder `403` con `code`
`ACCESS_DENIED`, como el resto de la API.

#### Scenario: Finalizar una clase de otro propietario
- **WHEN** el propietario autenticado envía `POST /api/class-sessions/{id}/finish` con el `id` de una clase en curso de
  otro propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND` y esa clase sigue en curso

#### Scenario: Resumen de una clase de otro propietario
- **WHEN** el propietario autenticado pide el resumen de una clase de otro propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND`

#### Scenario: Identificador no válido
- **WHEN** se envía `POST /api/class-sessions/abc/finish` o `GET /api/class-sessions/abc/summary`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

#### Scenario: Sin token CSRF
- **WHEN** se envía `POST /api/class-sessions/{id}/finish` con sesión pero sin token CSRF
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED` y la clase sigue en curso

#### Scenario: Sin sesión
- **WHEN** se llama a cualquiera de las dos operaciones sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`
