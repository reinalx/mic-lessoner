## ADDED Requirements

### Requirement: Errores por etiqueta de un periodo comparado con otro
El sistema SHALL responder `200` a `GET /api/metrics/errors-by-tag` con los errores por etiqueta del propietario
autenticado en dos tramos de fechas que manda el cliente: el periodo (`from`–`to`) y el periodo de comparación
(`compareFrom`–`compareTo`), con el mismo significado que en el resumen (días de calendario inclusivos en la zona
`timeZone`). La respuesta SHALL incluir los dos tramos (`period` y `comparisonPeriod`, con `days`), `errors` (errores
del periodo), `previousErrors` (errores del periodo de comparación), el ranking `tags`, `mostErrors` y `mostImproved`.
`errors` y `previousErrors` cuentan cada entrada de tipo error una sola vez, con el mismo criterio que `errors` del
resumen. Solo SHALL contar datos del propietario autenticado.

#### Scenario: Mes a medias frente a los mismos días del mes anterior
- **WHEN** el propietario pide `from=2026-12-01`, `to=2026-12-10`, `compareFrom=2026-11-01`, `compareTo=2026-11-10` y
  `timeZone=Europe/Madrid`
- **THEN** la respuesta es `200` con `period` `{from: 2026-12-01, to: 2026-12-10, days: 10}` y `comparisonPeriod`
  `{from: 2026-11-01, to: 2026-11-10, days: 10}`

#### Scenario: Mismos totales que el resumen
- **WHEN** en el periodo hay 14 errores, 3 de ellos con dos etiquetas
- **THEN** `errors` es 14, igual que `current.errors` del resumen con los mismos parámetros

#### Scenario: Datos de otro propietario
- **WHEN** otro propietario tiene errores con etiquetas en las mismas fechas
- **THEN** no cuentan en ninguna fila ni en los totales

### Requirement: Qué cuenta en cada etiqueta
Cada fila de `tags` SHALL llevar `tag` (`id` y `name` de la etiqueta, o `null` para «Sin etiqueta»), `errors` (entradas
de tipo error del periodo que tienen esa etiqueta, o ninguna etiqueta si `tag` es `null`) y `previousErrors` (lo mismo
en el periodo de comparación). Las entradas se asignan a cada tramo por el momento en que se apuntaron (`occurredAt`),
estén o no en una clase. Una entrada con varias etiquetas SHALL contar en cada una de ellas. Las mejoras, las entradas
eliminadas y las etiquetas eliminadas MUST NOT contar; una entrada cuyas etiquetas están todas eliminadas no cuenta en
ninguna fila (no es «Sin etiqueta»).

#### Scenario: Varias etiquetas
- **WHEN** en el periodo hay un error con «Gramática» y «Tiempos verbales» y otro solo con «Gramática»
- **THEN** «Gramática» tiene `errors` 2 y «Tiempos verbales» 1, y `errors` total es 2

#### Scenario: Sin etiqueta
- **WHEN** en el periodo hay 2 errores sin etiquetas
- **THEN** hay una fila con `tag` `null` y `errors` 2

#### Scenario: Las mejoras no cuentan
- **WHEN** en el periodo hay una mejora con «Preposiciones» y ningún error con ella
- **THEN** «Preposiciones» no aparece por esa mejora

#### Scenario: Etiqueta eliminada
- **WHEN** el propietario elimina «Artículos», que tenía 3 errores en el periodo
- **THEN** «Artículos» no aparece y esos errores no pasan a «Sin etiqueta»

#### Scenario: Entrada eliminada
- **WHEN** se elimina un error con «Vocabulario» del periodo
- **THEN** deja de contar en «Vocabulario» y en `errors`

### Requirement: Veredicto de cada etiqueta
Con datos de comparación, cada fila SHALL llevar `trend`:
- `NEW` si `previousErrors` es 0 (y `errors` es mayor que 0);
- `SAME` si la diferencia entre `errors` y `previousErrors` es menor que el 10 % de `previousErrors`;
- `UP` si `errors` es mayor que `previousErrors` y `DOWN` si es menor, en el resto de casos.

#### Scenario: Sube
- **WHEN** una etiqueta tiene 5 errores en el periodo y 4 en el de comparación
- **THEN** su `trend` es `UP`

#### Scenario: Estable por debajo del 10 %
- **WHEN** una etiqueta tiene 20 errores en el periodo y 21 en el de comparación
- **THEN** su `trend` es `SAME`

#### Scenario: El 10 % justo ya cuenta
- **WHEN** una etiqueta tiene 9 errores en el periodo y 10 en el de comparación
- **THEN** su `trend` es `DOWN`

#### Scenario: Nueva
- **WHEN** una etiqueta tiene 2 errores en el periodo y ninguno en el de comparación
- **THEN** su `trend` es `NEW` y `previousErrors` es 0

#### Scenario: Dejada de fallar
- **WHEN** una etiqueta tiene 0 errores en el periodo y 3 en el de comparación
- **THEN** aparece con `errors` 0, `previousErrors` 3 y `trend` `DOWN`

### Requirement: Orden del ranking
`tags` SHALL incluir las etiquetas (y «Sin etiqueta») con algún error en el periodo o en el periodo de comparación, y
MUST NOT incluir las que no tienen errores en ninguno de los dos. SHALL ordenarse por `errors` de mayor a menor; a
igualdad, por `errors − previousErrors` de mayor a menor (la que más ha subido primero); y a igualdad, por nombre en
orden alfabético en español sin distinguir mayúsculas ni tildes, con «Sin etiqueta» detrás de las etiquetas empatadas
con ella.

#### Scenario: Empate en errores
- **WHEN** «Preposiciones» tiene 3 errores (9 antes) y «Gramática» 3 (3 antes)
- **THEN** «Gramática» va antes que «Preposiciones»

#### Scenario: Empate completo
- **WHEN** «Vocabulario» y «Artículos» tienen 1 error ahora y 1 antes, y «Sin etiqueta» también
- **THEN** el orden es «Artículos», «Vocabulario» y «Sin etiqueta»

#### Scenario: Las que han bajado a cero al final
- **WHEN** «Collocations» tiene 0 errores ahora y 3 antes, y el resto de etiquetas tiene al menos 1 ahora
- **THEN** «Collocations» va detrás de todas ellas

#### Scenario: Sin errores en ningún tramo
- **WHEN** «Ortografía» no tiene errores en ninguno de los dos tramos
- **THEN** no aparece en `tags`

### Requirement: Etiquetas destacadas
- `mostErrors` SHALL ser las 3 primeras filas del ranking con `errors` mayor que 0 y `tag` distinto de `null`, en el
  orden del ranking (menos si no hay tantas).
- `mostImproved` SHALL ser, como mucho, 3 filas con `tag` distinto de `null`, `previousErrors` de al menos 3 y una
  bajada de más del 10 % (`previousErrors − errors` mayor que el 10 % de `previousErrors`), ordenadas por
  `previousErrors − errors` de mayor a menor y, a igualdad, por nombre. Puede incluir etiquetas con `errors` 0. Sin
  ninguna que cumpla, es una lista vacía.

#### Scenario: Dónde más fallo sin «Sin etiqueta»
- **WHEN** el ranking es «Sin etiqueta» (6), «Tiempos verbales» (5), «Gramática» (3), «Preposiciones» (3) y
  «Vocabulario» (2)
- **THEN** `mostErrors` es «Tiempos verbales», «Gramática» y «Preposiciones», en ese orden

#### Scenario: Menos de tres con errores
- **WHEN** solo dos etiquetas tienen errores en el periodo
- **THEN** `mostErrors` tiene esas dos

#### Scenario: Lo que he mejorado
- **WHEN** «Preposiciones» pasa de 9 a 3, «Collocations» de 3 a 0, «Vocabulario» de 4 a 2 y «Orden de palabras» de 2
  a 1
- **THEN** `mostImproved` es «Preposiciones», «Collocations» y «Vocabulario», en ese orden, y no incluye «Orden de
  palabras» porque antes tenía menos de 3

#### Scenario: Bajada del 10 % justo
- **WHEN** «Gramática» pasa de 10 a 9
- **THEN** no está en `mostImproved`

#### Scenario: Ninguna mejora
- **WHEN** ninguna etiqueta con al menos 3 errores antes ha bajado más del 10 %
- **THEN** `mostImproved` es una lista vacía

### Requirement: Sin datos de comparación en los errores por etiqueta
Cuando el periodo de comparación no tiene ninguna entrada ni ninguna clase terminada (el mismo criterio por el que el
resumen devuelve `previous` a `null`), el sistema SHALL devolver `previousErrors` a `null` en la respuesta y en cada
fila, `trend` a `null` en cada fila y `mostImproved` vacío, y el ranking SHALL incluir solo las etiquetas con errores en
el periodo.

#### Scenario: Primera semana de uso
- **WHEN** no hay entradas ni clases terminadas entre `compareFrom` y `compareTo` y en el periodo hay errores con
  «Gramática»
- **THEN** «Gramática» aparece con su `errors`, `previousErrors` `null` y `trend` `null`, y `mostImproved` está vacío

#### Scenario: Comparación con mejoras pero sin errores
- **WHEN** en el periodo de comparación solo hay mejoras y en el periodo hay errores con «Gramática»
- **THEN** `previousErrors` es 0 y «Gramática» tiene `trend` `NEW`

### Requirement: Periodo sin errores
Cuando el periodo no tiene errores, el sistema SHALL devolver `errors` 0, `mostErrors` vacío y en `tags` solo las
etiquetas con errores en el periodo de comparación, todas con `errors` 0 y `trend` `DOWN`; sin errores en ninguno de
los dos tramos, `tags` está vacío.

#### Scenario: Ningún error en este periodo
- **WHEN** el periodo no tiene errores y el de comparación tiene 19, 6 de ellos con «Preposiciones»
- **THEN** `errors` es 0, `previousErrors` es 19, `mostErrors` está vacío y «Preposiciones» aparece con `errors` 0 y
  `trend` `DOWN` (y en `mostImproved`)

#### Scenario: Sin errores en ninguno de los dos
- **WHEN** ninguno de los dos tramos tiene errores
- **THEN** `tags`, `mostErrors` y `mostImproved` están vacíos

### Requirement: Parámetros de los errores por etiqueta
El sistema SHALL exigir `from`, `to`, `compareFrom`, `compareTo` (fechas `YYYY-MM-DD`) y `timeZone` (zona horaria IANA
de región) y SHALL responder `400` en Problem Details con `code` `VALIDATION_ERROR` y el campo afectado en `errors` en
los mismos casos que el resumen: falta alguno, una fecha no es válida, `to` es anterior a `from` (campo `to`),
`compareTo` es anterior a `compareFrom` (campo `compareTo`) o `timeZone` no es una zona de región (campo `timeZone`).
Sin sesión, SHALL responder `401`.

#### Scenario: Periodo al revés
- **WHEN** se pide `from=2026-12-12` y `to=2026-12-10`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error en el campo `to`

#### Scenario: Zona horaria no válida
- **WHEN** se pide `timeZone=+01:00`
- **THEN** la respuesta es `400` con un error en el campo `timeZone`

#### Scenario: Sin sesión
- **WHEN** se piden los errores por etiqueta sin cookie de sesión
- **THEN** la respuesta es `401`
