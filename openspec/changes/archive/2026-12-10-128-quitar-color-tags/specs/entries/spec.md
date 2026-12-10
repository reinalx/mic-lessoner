## MODIFIED Requirements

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
