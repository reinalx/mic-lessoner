## MODIFIED Requirements

### Requirement: Etiquetas más repetidas de una clase
`topTags` SHALL ordenar las etiquetas por el número de entradas de la clase que las tienen, de más a menos, y a igual
número, por nombre en orden alfabético en español sin distinguir mayúsculas ni tildes, como el listado de etiquetas.
SHALL incluir solo etiquetas no eliminadas que aparezcan en alguna entrada de la clase y como mucho 3. Una etiqueta
eliminada MUST NOT aparecer ni ocupar puesto, aunque la tengan entradas de la clase.

#### Scenario: Tres etiquetas con empate
- **WHEN** en una clase Gramática aparece en 2 entradas y Traducción literal, Preposiciones y Vocabulario en 1 cada una
- **THEN** `topTags` trae Gramática con `count` `2`, Preposiciones con `1` y Traducción literal con `1`, en ese orden

#### Scenario: Menos de tres etiquetas
- **WHEN** las entradas de la clase solo usan Preposiciones
- **THEN** `topTags` trae solo Preposiciones

#### Scenario: Entradas sin etiquetas
- **WHEN** ninguna entrada de la clase tiene etiquetas
- **THEN** `topTags` es una lista vacía

#### Scenario: Etiqueta eliminada
- **WHEN** en una clase Artículos aparece en 3 entradas y Gramática en 1, y el propietario elimina Artículos
- **THEN** `topTags` trae solo Gramática con `count` `1`
