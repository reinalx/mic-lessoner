## MODIFIED Requirements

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
Toda respuesta que devuelve una entrada SHALL incluir `tags`: la lista de sus etiquetas, cada una con `id`, `name` y
`color`, en orden alfabético en español sin distinguir mayúsculas ni tildes, y vacía si la entrada no tiene ninguna.
Las etiquetas eliminadas que tenga la entrada SHALL incluirse igual que las demás, sin ninguna marca.

#### Scenario: Orden de las etiquetas de una entrada
- **WHEN** se registra una entrada con Vocabulario, Artículos y Gramática
- **THEN** `tags` trae Artículos, Gramática y Vocabulario, en ese orden, cada una con su `id`, `name` y `color`

#### Scenario: Entrada editada
- **WHEN** se edita la explicación de una entrada con Preposiciones
- **THEN** la respuesta `200` trae `tags` con Preposiciones

#### Scenario: Entrada con una etiqueta eliminada
- **WHEN** el propietario elimina Artículos y pide el listado de entradas
- **THEN** las entradas que tenían Artículos la siguen trayendo en `tags`, con su `id`, `name` y `color`
