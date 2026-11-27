## ADDED Requirements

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
`GET /api/entries` SHALL aceptar el parámetro opcional y repetible `tagId` (hasta 50 ids) y, con él, devolver las
entradas que tengan **al menos una** de esas etiquetas, cada una una sola vez. Un id que no corresponde a ninguna
etiqueta del propietario MUST no coincidir con ninguna entrada, sin error. Un id con formato no válido o más de 50 ids
MUST responder `400` con `code` `VALIDATION_ERROR` en Problem Details.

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
