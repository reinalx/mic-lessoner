## MODIFIED Requirements

### Requirement: Contadores de errores y mejoras de una clase
La consulta de las entradas de una clase SHALL devolver en `errorCount` el número de sus entradas de tipo `ERROR` y en
`improvementCount` el de las de tipo `IMPROVEMENT`, y los dos SHALL sumar el total de `entries`. Al cambiar el tipo de
una entrada, los dos contadores de su clase SHALL reflejarlo en la siguiente consulta.

#### Scenario: Errores y mejoras
- **WHEN** una clase tiene tres errores y una mejora y se consultan sus entradas
- **THEN** `errorCount` es `3` e `improvementCount` es `1`

#### Scenario: Cambiar el tipo de una entrada
- **WHEN** en esa clase se cambia uno de los errores a `IMPROVEMENT` y se vuelven a consultar sus entradas
- **THEN** `errorCount` es `2` e `improvementCount` es `2`

## ADDED Requirements

### Requirement: Contadores por tipo en el resumen y el listado de clases
El resumen de una clase (`GET /api/class-sessions/{id}/summary`) y cada clase del listado (`GET /api/class-sessions`)
SHALL devolver en `errorCount` e `improvementCount` cuántas de sus entradas son de tipo `ERROR` y cuántas de tipo
`IMPROVEMENT`. `pendingCount` SHALL contar las pendientes de los dos tipos.

#### Scenario: Resumen con mejoras
- **WHEN** una clase finalizada tiene cinco errores y dos mejoras, una de ellas pendiente, y se pide su resumen
- **THEN** `errorCount` es `5`, `improvementCount` es `2` y `pendingCount` cuenta esa mejora

#### Scenario: Listado con mejoras
- **WHEN** se listan las clases y una de ellas tiene una mejora
- **THEN** esa clase trae `improvementCount` `1`
