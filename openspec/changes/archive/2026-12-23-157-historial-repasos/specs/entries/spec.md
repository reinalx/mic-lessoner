## MODIFIED Requirements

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
