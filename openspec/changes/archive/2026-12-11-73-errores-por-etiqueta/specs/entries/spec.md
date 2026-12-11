## MODIFIED Requirements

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
