## MODIFIED Requirements

### Requirement: Catálogo inicial de etiquetas
Cada propietario SHALL tener, desde el primer uso y sin crearlas, estas etiquetas: Gramática, Tiempos verbales,
Preposiciones, Artículos, Orden de palabras, Vocabulario, Traducción literal, False friends, Collocations, Phrasal
verbs, Pronunciación y Ortografía. El sistema SHALL crear el catálogo una sola vez por propietario: MUST NOT
duplicarlo al reiniciarse ni volver a crearlo después, aunque se ejecute varias veces a la vez. Las etiquetas de un
propietario MUST NOT verse ni usarse desde otro.

#### Scenario: Primer uso
- **WHEN** un usuario recién creado pide `GET /api/tags` con una sesión válida
- **THEN** la respuesta es `200` con 12 etiquetas, una por cada nombre del catálogo

#### Scenario: El catálogo no se duplica
- **WHEN** la aplicación se reinicia, o la creación del catálogo se ejecuta dos veces a la vez para el mismo
  propietario
- **THEN** el propietario sigue teniendo una sola etiqueta con cada nombre del catálogo

#### Scenario: Etiquetas de otro propietario
- **WHEN** existe una etiqueta de otro propietario y el propietario de la sesión pide `GET /api/tags`
- **THEN** la respuesta no la incluye

#### Scenario: Un usuario más
- **WHEN** un usuario ha renombrado y eliminado etiquetas del catálogo y después se crea otro usuario
- **THEN** el nuevo tiene las 12 etiquetas originales y las del primero no cambian
