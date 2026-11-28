# tags Specification

## Purpose
Clasificar las entradas de Lessoner por tipo de error con etiquetas: el catálogo inicial que tiene cada propietario
desde el primer uso, el color que distingue a cada etiqueta y el listado de etiquetas, con las más usadas primero.

## Requirements

### Requirement: Catálogo inicial de etiquetas
Cada propietario SHALL tener, desde el primer uso y sin crearlas, estas etiquetas: Gramática, Tiempos verbales,
Preposiciones, Artículos, Orden de palabras, Vocabulario, Traducción literal, False friends, Collocations, Phrasal
verbs, Pronunciación y Ortografía. El sistema SHALL crear el catálogo una sola vez por propietario: MUST NOT
duplicarlo al reiniciarse ni volver a crearlo después, aunque se ejecute varias veces a la vez. Las etiquetas de un
propietario MUST NOT verse ni usarse desde otro.

#### Scenario: Primer uso
- **WHEN** el propietario, recién desplegada la aplicación, pide `GET /api/tags` con una sesión válida
- **THEN** la respuesta es `200` con 12 etiquetas, una por cada nombre del catálogo

#### Scenario: El catálogo no se duplica
- **WHEN** la aplicación se reinicia, o la creación del catálogo se ejecuta dos veces a la vez para el mismo
  propietario
- **THEN** el propietario sigue teniendo una sola etiqueta con cada nombre del catálogo

#### Scenario: Etiquetas de otro propietario
- **WHEN** existe una etiqueta de otro propietario y el propietario de la sesión pide `GET /api/tags`
- **THEN** la respuesta no la incluye

### Requirement: Color de cada etiqueta
Cada etiqueta SHALL tener un `color`, que es una clave de una paleta cerrada de 12: `INDIGO`, `GREEN`, `ORANGE`,
`PINK`, `SKY`, `PURPLE`, `YELLOW`, `TEAL`, `LIME`, `CYAN`, `RED` y `SLATE`. Las etiquetas del catálogo inicial SHALL
tener colores distintos entre sí, con esta asignación: Gramática `INDIGO`, Tiempos verbales `GREEN`, Preposiciones
`ORANGE`, Vocabulario `PINK`, Traducción literal `SKY`, False friends `PURPLE`, Orden de palabras `YELLOW`,
Pronunciación `TEAL`, Artículos `LIME`, Collocations `CYAN`, Phrasal verbs `RED` y Ortografía `SLATE`. El color de una
etiqueta MUST NOT cambiar porque se usen, se creen o desaparezcan otras etiquetas.

#### Scenario: Colores del catálogo
- **WHEN** se piden las etiquetas por primera vez
- **THEN** Gramática tiene `color` `INDIGO`, Preposiciones `ORANGE` y Ortografía `SLATE`
- **AND** no hay dos etiquetas con el mismo `color`

#### Scenario: El color no cambia con el uso
- **WHEN** se registran varias entradas con Preposiciones y se vuelven a pedir las etiquetas
- **THEN** cada etiqueta conserva el `color` que tenía

### Requirement: Listado de etiquetas por uso
El sistema SHALL responder a `GET /api/tags`, con una sesión válida, `200` con la lista de etiquetas del propietario,
cada una con `id`, `name` y `color`. La lista SHALL ir ordenada por el número de entradas del propietario que tienen
cada etiqueta, de más a menos. A igual número, SHALL ir por orden alfabético en español, sin distinguir mayúsculas ni
tildes. Sin sesión válida, SHALL responder `401` (`UNAUTHENTICATED` o `SESSION_EXPIRED`).

#### Scenario: Sin entradas
- **WHEN** el propietario aún no tiene entradas con etiquetas y pide `GET /api/tags`
- **THEN** las etiquetas vienen en orden alfabético: Artículos, Collocations, False friends, Gramática, Orden de
  palabras, Ortografía, Phrasal verbs, Preposiciones, Pronunciación, Tiempos verbales, Traducción literal y
  Vocabulario

#### Scenario: Las más usadas primero
- **WHEN** el propietario tiene 3 entradas con Preposiciones, 1 con Gramática y 1 con Preposiciones y Gramática
- **THEN** la lista empieza por Preposiciones y Gramática, y sigue con las demás en orden alfabético

#### Scenario: El orden cambia al usar una etiqueta
- **WHEN** después se registran 5 entradas con Vocabulario
- **THEN** la lista empieza por Vocabulario

#### Scenario: Sin sesión
- **WHEN** se pide `GET /api/tags` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`
