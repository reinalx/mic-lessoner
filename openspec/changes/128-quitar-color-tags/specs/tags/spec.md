## MODIFIED Requirements

### Requirement: Listado de etiquetas por uso
El sistema SHALL responder a `GET /api/tags`, con una sesión válida, `200` con la lista de etiquetas no eliminadas del
propietario, cada una con `id`, `name` y `entryCount`. `entryCount` SHALL ser el número de entradas del
propietario que tienen la etiqueta, sin contar las entradas eliminadas. La lista SHALL ir ordenada por `entryCount`, de
más a menos. A igual número, SHALL ir por orden alfabético en español, sin distinguir mayúsculas ni tildes. Las
etiquetas eliminadas MUST NOT aparecer. Sin sesión válida, SHALL responder `401` (`UNAUTHENTICATED` o
`SESSION_EXPIRED`).

#### Scenario: Sin entradas
- **WHEN** el propietario aún no tiene entradas con etiquetas y pide `GET /api/tags`
- **THEN** las etiquetas vienen en orden alfabético: Artículos, Collocations, False friends, Gramática, Orden de
  palabras, Ortografía, Phrasal verbs, Preposiciones, Pronunciación, Tiempos verbales, Traducción literal y
  Vocabulario, todas con `entryCount` `0`

#### Scenario: Las más usadas primero
- **WHEN** el propietario tiene 3 entradas con Preposiciones, 1 con Gramática y 1 con Preposiciones y Gramática
- **THEN** la lista empieza por Preposiciones con `entryCount` `4` y Gramática con `2`, y sigue con las demás en orden
  alfabético

#### Scenario: El orden cambia al usar una etiqueta
- **WHEN** después se registran 5 entradas con Vocabulario
- **THEN** la lista empieza por Vocabulario

#### Scenario: Las entradas eliminadas no cuentan
- **WHEN** el propietario tiene 2 entradas con Artículos y elimina una
- **THEN** Artículos tiene `entryCount` `1`

#### Scenario: Sin las etiquetas eliminadas
- **WHEN** el propietario elimina Ortografía y pide `GET /api/tags`
- **THEN** la lista no incluye Ortografía

#### Scenario: Sin sesión
- **WHEN** se pide `GET /api/tags` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`

#### Scenario: Sin color
- **WHEN** el propietario pide `GET /api/tags`
- **THEN** cada etiqueta trae `id`, `name` y `entryCount`, y ninguna trae `color`

### Requirement: Crear una etiqueta
El sistema SHALL responder a `POST /api/tags` con `name`, con una sesión válida y el token CSRF, `201` con la etiqueta
nueva (`id`, `name` y `entryCount` `0`). Desde ese momento SHALL aparecer en `GET /api/tags` y poder asignarse
a entradas. Si el propietario ya tiene una etiqueta no eliminada con ese nombre sin distinguir mayúsculas ni tildes,
SHALL
responder `409` en Problem Details con `code` `TAG_NAME_IN_USE`, el `id` y el nombre de la existente en
`details.tagId` y `details.name`, y MUST NOT crear nada.

#### Scenario: Etiqueta nueva
- **WHEN** el propietario envía `POST /api/tags` con `name` «Inglés de oficina»
- **THEN** la respuesta es `201` con `name` «Inglés de oficina» y `entryCount` `0`
- **AND** `GET /api/tags` la incluye

#### Scenario: Nombre en uso
- **WHEN** el propietario envía `POST /api/tags` con `name` «gramatica»
- **THEN** la respuesta es `409` con `code` `TAG_NAME_IN_USE`, `details.tagId` el `id` de Gramática y
  `details.name` «Gramática»

#### Scenario: Sin token CSRF
- **WHEN** se envía `POST /api/tags` sin el token CSRF
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED`

### Requirement: Recuperar una etiqueta eliminada al crearla
Si `POST /api/tags` llega con el nombre, sin distinguir mayúsculas ni tildes, de una etiqueta eliminada del
propietario, el
sistema SHALL recuperarla en lugar de crear otra: responde `200` con esa etiqueta, su `id`, su nombre de antes y su
`entryCount`. La etiqueta recuperada SHALL volver a aparecer en `GET /api/tags`, a poder asignarse y a
contar en los filtros, y sus entradas SHALL seguir teniéndola.

#### Scenario: Recuperar con sus entradas
- **WHEN** el propietario elimina «Modismos», que está en 5 entradas, y después envía `POST /api/tags` con `name`
  «modismos»
- **THEN** la respuesta es `200` con el mismo `id`, `name` «Modismos» y `entryCount` `5`
- **AND** `GET /api/tags` vuelve a incluirla

#### Scenario: Recuperar escribiendo sin tildes
- **WHEN** el propietario elimina «Pronunciación» y después envía `POST /api/tags` con `name` «pronunciacion»
- **THEN** la respuesta es `200` con el `id` de Pronunciación y `name` «Pronunciación»

### Requirement: Renombrar una etiqueta
El sistema SHALL responder a `PATCH /api/tags/{tagId}` con `name`, con una sesión válida y el token CSRF, `200` con la
etiqueta renombrada (`id`, `name` y `entryCount`). El nombre nuevo SHALL verse en todas las respuestas que
incluyen la etiqueta, también en las entradas que ya la tenían. Renombrar a un nombre que solo cambia en mayúsculas o
tildes, o al mismo nombre, SHALL valer. Si otra etiqueta no eliminada del propietario se llama así, sin distinguir
mayúsculas ni tildes, SHALL responder `409` con
`code` `TAG_NAME_IN_USE`; si se llama así una eliminada, `409` con `code` `TAG_NAME_DELETED`; en los dos casos con
`details.tagId` y `details.name` de esa otra etiqueta y sin cambiar nada. Si la etiqueta no existe, es de otro
propietario o está eliminada, SHALL responder `404` con `code` `TAG_NOT_FOUND`. Las etiquetas del catálogo inicial
SHALL poder renombrarse igual que las demás.

#### Scenario: Renombrar una del catálogo
- **WHEN** el propietario renombra Artículos, que está en 9 entradas, a «Articles»
- **THEN** la respuesta es `200` con `name` «Articles» y `entryCount` `9`
- **AND** las 9 entradas devuelven la etiqueta con `name` «Articles»

#### Scenario: Cambiar solo las mayúsculas o las tildes
- **WHEN** el propietario renombra «Ingles de oficina» a «Inglés de oficina»
- **THEN** la respuesta es `200` con `name` «Inglés de oficina»

#### Scenario: Nombre de otra etiqueta
- **WHEN** el propietario renombra Artículos a «GRAMATICA»
- **THEN** la respuesta es `409` con `code` `TAG_NAME_IN_USE` y `details.name` «Gramática»
- **AND** Artículos conserva su nombre

#### Scenario: Nombre de una eliminada
- **WHEN** el propietario ha eliminado «Pronunciación» y renombra Artículos a «pronunciacion»
- **THEN** la respuesta es `409` con `code` `TAG_NAME_DELETED` y `details.name` «Pronunciación»
- **AND** Artículos conserva su nombre

#### Scenario: Etiqueta eliminada o de otro propietario
- **WHEN** se envía `PATCH /api/tags/{tagId}` con el `id` de una etiqueta eliminada o de otro propietario
- **THEN** la respuesta es `404` con `code` `TAG_NOT_FOUND`

### Requirement: Listado de etiquetas eliminadas
El sistema SHALL responder a `GET /api/tags/deleted`, con una sesión válida, `200` con las etiquetas eliminadas del
propietario, cada una con `id`, `name` y `entryCount`, en orden alfabético en español sin distinguir
mayúsculas ni tildes. Sin sesión válida, SHALL responder `401`.

#### Scenario: Una eliminada
- **WHEN** el propietario ha eliminado «Modismos», que está en 5 entradas, y pide `GET /api/tags/deleted`
- **THEN** la respuesta es `200` con «Modismos» y `entryCount` `5`

#### Scenario: Sin eliminadas
- **WHEN** el propietario no ha eliminado ninguna etiqueta
- **THEN** la respuesta es `200` con una lista vacía

## REMOVED Requirements

### Requirement: Color de cada etiqueta
**Reason**: La SPA muestra las etiquetas neutras (reinalx/mic-lessoner#127) y ya no usa el color.
**Migration**: `color` desaparece de todas las respuestas; los clientes dejan de leerlo y no hay campo que lo sustituya.
