## ADDED Requirements

### Requirement: Consultar las entradas de una clase
El sistema SHALL devolver en `GET /api/class-sessions/{id}/entries` todas las entradas de esa clase del propietario
autenticado, esté en curso o finalizada, con `200` y el cuerpo
`{ errorCount, improvementCount, entries }`. `entries` SHALL venir ordenada de la más reciente a la más antigua por
`occurredAt` y, a igualdad, por la fecha de creación, y cada elemento SHALL tener la misma forma que la entrada que
devuelve `POST /api/entries`. Una clase sin entradas SHALL responder `200` con la lista vacía y los dos contadores a
`0`. La respuesta no se pagina.

#### Scenario: Clase en curso con entradas
- **WHEN** el propietario tiene en curso una clase con tres entradas registradas a las 18:06, 18:14 y 18:41, y envía
  `GET /api/class-sessions/{id}/entries` con el `id` de esa clase
- **THEN** la respuesta es `200` con `entries` en el orden 18:41, 18:14, 18:06
- **AND** cada entrada trae `id`, `originalText`, `correctedText`, `explanation`, `pending`, `occurredAt`, `createdAt`,
  `updatedAt` y `classSessionId` igual al `id` de la clase

#### Scenario: Recién empezada
- **WHEN** el propietario consulta las entradas de una clase recién empezada
- **THEN** la respuesta es `200` con `entries` vacía, `errorCount` `0` e `improvementCount` `0`

#### Scenario: Clase finalizada
- **WHEN** el propietario consulta las entradas de una clase suya que ya tiene hora de fin
- **THEN** la respuesta es `200` con las entradas que se registraron durante ella

#### Scenario: Solo las entradas de esa clase
- **WHEN** el propietario tiene entradas sin clase y entradas de otra clase, y consulta las de una clase concreta
- **THEN** `entries` solo trae las entradas asociadas a esa clase

### Requirement: Contadores de errores y mejoras de una clase
La consulta de las entradas de una clase SHALL devolver en `errorCount` el número de sus entradas que son errores y en
`improvementCount` el de las que son mejoras, y los dos SHALL sumar el total de `entries`. Mientras las entradas no
tengan tipo, toda entrada SHALL contar como error, de modo que `errorCount` es el total de entradas e
`improvementCount` es `0`.

#### Scenario: Antes de que exista el tipo de entrada
- **WHEN** una clase tiene cuatro entradas y se consultan sus entradas
- **THEN** `errorCount` es `4` e `improvementCount` es `0`

### Requirement: Las entradas de una clase son del propietario
El sistema SHALL filtrar por el propietario autenticado tanto la clase como sus entradas. Si la clase no existe o es
de otro propietario, SHALL responder `404` en Problem Details con `code` `RESOURCE_NOT_FOUND`, sin distinguir los dos
casos. Si el `id` no es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR`. Sin sesión válida, SHALL
responder `401`, como el resto de la API.

#### Scenario: Clase de otro propietario
- **WHEN** el propietario autenticado envía `GET /api/class-sessions/{id}/entries` con el `id` de una clase de otro
  propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND` y no revela sus entradas

#### Scenario: Clase inexistente
- **WHEN** se consulta con un `id` que no corresponde a ninguna clase
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND`

#### Scenario: Identificador no válido
- **WHEN** se consulta `GET /api/class-sessions/abc/entries`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

#### Scenario: Sin sesión
- **WHEN** se consulta `GET /api/class-sessions/{id}/entries` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`
