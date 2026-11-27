## ADDED Requirements

### Requirement: Buscar entradas por texto
`GET /api/entries` SHALL aceptar el parámetro opcional `q` y, cuando llega, devolver solo las entradas del propietario
autenticado en las que la búsqueda coincide con alguno de estos textos: la frase original (`originalText`), la forma
correcta (`correctedText`), la explicación (`explanation`), el nombre de alguna de sus etiquetas o el título de su
clase. Cada entrada SHALL salir una sola vez aunque coincida en varios sitios o en varias etiquetas. La búsqueda MUST
combinarse (Y) con el resto de parámetros del listado (`pending` y los filtros de periodo, tipo, etiquetas y clase), y
`totalElements` y `totalPages` SHALL contar solo las entradas que cumplen todo. El orden y la paginación SHALL ser los
del listado sin búsqueda.

#### Scenario: Coincide en la frase original, la forma correcta o la explicación
- **WHEN** el propietario tiene una entrada con `originalText` «It is expected that the guys will come.», otra con
  `correctedText` «The bridge was built in 1990.» y otra con la explicación «Con «since» la acción sigue hasta hoy.»,
  y pide `q` `expected`, `built` y `since`
- **THEN** cada búsqueda devuelve la entrada correspondiente y no las demás

#### Scenario: Coincide en el nombre de una etiqueta
- **WHEN** una entrada tiene la etiqueta «Preposiciones» y ningún texto con «prepo», y el propietario pide `q` `prepo`
- **THEN** la entrada sale en `items`

#### Scenario: Coincide en el título de la clase
- **WHEN** dos entradas son de la clase «Clase con Sarah», otra de una clase sin título y otra sin clase, y el
  propietario pide `q` `sarah`
- **THEN** `items` trae solo las dos entradas de «Clase con Sarah» y `totalElements` es `2`

#### Scenario: Sin duplicados
- **WHEN** una entrada coincide en su frase original, en dos de sus etiquetas y en su clase
- **THEN** sale una sola vez en `items` y `totalElements` la cuenta una vez

#### Scenario: Combinada con los filtros
- **WHEN** el propietario pide `q` `expected` y `pending` `true`, y solo una de las tres entradas que contienen
  «expected» está pendiente
- **THEN** `items` trae solo esa entrada y `totalElements` es `1`

#### Scenario: Orden por fecha
- **WHEN** varias entradas coinciden con la búsqueda, unas exactamente y otras con un error de escritura
- **THEN** salen ordenadas por `occurredAt`, `createdAt` e `id` descendentes, como sin búsqueda

#### Scenario: Sin coincidencias
- **WHEN** ninguna entrada coincide con `q` `phrasal verb`
- **THEN** la respuesta es `200` con `items` vacío, `totalElements` `0` y `highlights` vacío

#### Scenario: Solo entradas del propietario
- **WHEN** otro propietario tiene una entrada, una etiqueta y una clase que coinciden con la búsqueda
- **THEN** ninguna de sus entradas sale en `items` ni cuenta en `totalElements`

### Requirement: Sin distinguir mayúsculas ni tildes
La comparación SHALL ignorar mayúsculas y tildes (y demás marcas diacríticas) tanto en la búsqueda como en los textos.

#### Scenario: Mayúsculas
- **WHEN** una entrada tiene la etiqueta «Gramática» y el propietario pide `q` `GRAMATICA`
- **THEN** la entrada sale en `items`

#### Scenario: Tildes en el texto o en la búsqueda
- **WHEN** una entrada tiene la explicación «Suena más natural con la pasiva» y el propietario pide `q` `mas natural` y
  después `pasívá`
- **THEN** las dos búsquedas devuelven la entrada

### Requirement: Tolerancia moderada a errores de escritura
Una entrada SHALL coincidir si algún campo contiene la búsqueda tal cual o si cada palabra de la búsqueda encaja con
alguna palabra de ese mismo campo. Una palabra buscada SHALL encajar con una palabra del texto si esta empieza por
ella; además, si la palabra buscada tiene 5 letras o más, SHALL encajar con una palabra (o con su comienzo de la misma
longitud) que se diferencie en un error como mucho, o en dos errores como mucho si tiene 8 letras o más. Un error es
una letra cambiada, de más o de menos, o dos letras seguidas intercambiadas. Las palabras buscadas de menos de 5 letras
MUST NOT tolerar errores.

#### Scenario: Letras intercambiadas
- **WHEN** una entrada tiene la forma correcta «I will receive it tomorrow.» y el propietario pide `q` `recieve`
- **THEN** la entrada sale en `items`

#### Scenario: Letra de menos
- **WHEN** una entrada tiene «She explained the problem to me.» y el propietario pide `q` `explaned`, y otra tiene
  «The guys are expected to come.» y pide `q` `expectd`
- **THEN** cada búsqueda devuelve su entrada

#### Scenario: Palabra empezada
- **WHEN** una entrada tiene la forma correcta «The guys are expected to come.» y el propietario pide `q` `expec`
- **THEN** la entrada sale en `items`

#### Scenario: Expresión con un error
- **WHEN** una entrada tiene la forma correcta «The guys are expected to come.» y el propietario pide `q`
  `expectd to come`
- **THEN** la entrada sale en `items`

#### Scenario: Palabras cortas sin tolerancia
- **WHEN** una entrada tiene la frase «The cat is black.» y ninguna contiene «car», y el propietario pide `q` `car`
- **THEN** la respuesta no trae esa entrada

#### Scenario: Dos errores en una palabra larga
- **WHEN** una entrada tiene «She explained the problem to me.» y el propietario pide `q` `exsplaind` (9 letras, una
  de más y una de menos)
- **THEN** la entrada sale en `items`

#### Scenario: Demasiados errores
- **WHEN** una entrada tiene «I will receive it tomorrow.» y el propietario pide `q` `reseeve` (7 letras, dos letras
  cambiadas)
- **THEN** la respuesta no trae esa entrada

#### Scenario: Palabras repartidas entre campos
- **WHEN** una entrada tiene «phrasal» solo en la explicación y «verb» solo en la frase original, y ningún campo
  contiene «phrasal verb»
- **THEN** la búsqueda `q` `phrasal verb` no la devuelve

### Requirement: Tramos que coinciden
Cuando llega `q`, la respuesta SHALL incluir `highlights` con un elemento por cada entrada de `items`: su `entryId` y
los tramos que coinciden en `originalText`, `correctedText` y `explanation`, y en `tags` uno por cada etiqueta cuyo
nombre coincide, con su `tagId` y sus tramos. Cada tramo SHALL ser `{ start, end }`, con `start` incluido y `end`
excluido, en unidades UTF-16 sobre el texto tal como se devuelve en la entrada. Si el campo contiene la búsqueda tal
cual, los tramos SHALL ser cada aparición de la búsqueda; si coincide por palabras, SHALL ser cada palabra completa del
texto que encaja. Un campo que no coincide SHALL llevar la lista vacía. Sin `q`, la respuesta MUST NOT incluir
`highlights`.

#### Scenario: Tramo exacto
- **WHEN** una entrada tiene `originalText` «It is expected that the guys will come.» y el propietario pide `q`
  `EXPECTED`
- **THEN** su elemento de `highlights` trae en `originalText` el tramo `{ start: 6, end: 14 }`

#### Scenario: Tramo de una palabra con error
- **WHEN** una entrada tiene `correctedText` «The guys are expected to come.» y la explicación «sujeto + «be expected
  to»», y el propietario pide `q` `expectd`
- **THEN** su elemento trae la palabra completa «expected» en `correctedText` y en `explanation`

#### Scenario: Tramo con tildes
- **WHEN** una entrada tiene la explicación «Suena más natural» y el propietario pide `q` `mas`
- **THEN** el tramo de `explanation` cubre «más» en el texto original

#### Scenario: Tramo en una etiqueta
- **WHEN** una entrada tiene las etiquetas «Gramática» y «Preposiciones» y el propietario pide `q` `prepo`
- **THEN** su elemento trae en `tags` solo la etiqueta «Preposiciones» con el tramo `{ start: 0, end: 5 }`

#### Scenario: Solo coincide la clase
- **WHEN** una entrada sale solo porque su clase se llama «Clase con Sarah» y el propietario pidió `q` `sarah`
- **THEN** su elemento trae `originalText`, `correctedText`, `explanation` y `tags` vacíos

#### Scenario: Sin búsqueda
- **WHEN** el propietario pide `GET /api/entries` sin `q`
- **THEN** la respuesta no trae `highlights`

### Requirement: Validar la búsqueda
El sistema SHALL quitar los espacios de los extremos de `q` y unir los espacios seguidos en uno. Si el resultado tiene
menos de 2 o más de 100 caracteres, MUST responder `400` con el código `VALIDATION_ERROR` y el campo `q` en `errors`.

#### Scenario: Demasiado corta
- **WHEN** se pide el listado con `q` `a` o con `q` `  a  `
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el campo `q`

#### Scenario: Demasiado larga
- **WHEN** se pide el listado con un `q` de 101 caracteres
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el campo `q`

#### Scenario: Espacios de sobra
- **WHEN** se pide el listado con `q` `  expected   to  `
- **THEN** la búsqueda es «expected to»
