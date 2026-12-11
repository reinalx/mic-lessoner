# metrics Specification

## Purpose
Dar al propietario los indicadores de su evolución: el resumen de un periodo de fechas comparado con otro periodo, para
saber de un vistazo si comete menos errores.

## Requirements

### Requirement: Resumen de un periodo comparado con otro
El sistema SHALL responder `200` a `GET /api/metrics/summary` con el resumen del propietario autenticado para dos tramos
de fechas que manda el cliente: el periodo (`from`–`to`) y el periodo de comparación (`compareFrom`–`compareTo`). Las
fechas son días de calendario inclusivos en la zona horaria `timeZone` del cliente: un tramo empieza a las 00:00 de su
primer día y acaba justo antes de las 00:00 del día siguiente al último. La respuesta SHALL incluir los dos tramos con
su duración en días (`days`), `sameLength` (`true` si los dos duran los mismos días), los indicadores del periodo
(`current`), los del periodo de comparación (`previous`) y las variaciones (`changes`). Solo SHALL contar datos del
propietario autenticado.

#### Scenario: Mes a medias frente a los mismos días del mes anterior
- **WHEN** el propietario pide `from=2026-12-01`, `to=2026-12-10`, `compareFrom=2026-11-01`, `compareTo=2026-11-10` y
  `timeZone=Europe/Madrid`
- **THEN** la respuesta es `200` con `period` `{from: 2026-12-01, to: 2026-12-10, days: 10}`, `comparisonPeriod`
  `{from: 2026-11-01, to: 2026-11-10, days: 10}` y `sameLength` `true`

#### Scenario: Límites del día en la zona del cliente
- **WHEN** hay un error apuntado el 10 de diciembre a las 23:30 en Madrid (22:30 UTC) y otro el 11 de diciembre a las
  00:10 en Madrid, y se pide `to=2026-12-10` con `timeZone=Europe/Madrid`
- **THEN** el primero cuenta en el periodo y el segundo no

#### Scenario: Datos de otro propietario
- **WHEN** otro propietario tiene entradas y clases en las mismas fechas
- **THEN** no cuentan en ningún indicador

### Requirement: Indicadores de un periodo
Para cada tramo, el sistema SHALL calcular:
- `errors` y `improvements`: entradas de tipo error y de tipo mejora apuntadas (`occurredAt`) dentro del tramo, estén
  en una clase terminada, en la clase en curso o sin clase. Las entradas eliminadas no cuentan;
- `classes`: clases terminadas que empezaron dentro del tramo. La clase en curso no cuenta;
- `errorsPerClass`: errores de esas clases terminadas dividido entre `classes`, redondeado a un decimal (mitad hacia
  arriba). Una clase terminada sin errores cuenta como clase. Es `null` si `classes` es 0;
- `errorsPerImprovement`: `errors` dividido entre `improvements`, redondeado a un decimal. Es `null` si `improvements`
  es 0.

#### Scenario: Media solo con clases terminadas
- **WHEN** en el periodo hay dos clases terminadas con 4 y 0 errores, una clase en curso con 3 errores y 2 errores sin
  clase
- **THEN** `errors` es 9, `classes` es 2 y `errorsPerClass` es 2.0

#### Scenario: Media redondeada a un decimal
- **WHEN** en el periodo hay tres clases terminadas con 10 errores en total
- **THEN** `errorsPerClass` es 3.3

#### Scenario: Sin clases terminadas
- **WHEN** en el periodo hay errores pero ninguna clase terminada
- **THEN** `classes` es 0 y `errorsPerClass` es `null`

#### Scenario: Proporción entre errores y mejoras
- **WHEN** en el periodo hay 14 errores y 6 mejoras
- **THEN** `errorsPerImprovement` es 2.3

#### Scenario: Sin mejoras
- **WHEN** en el periodo hay errores y ninguna mejora
- **THEN** `errorsPerImprovement` es `null`

#### Scenario: Entrada eliminada
- **WHEN** se elimina un error del periodo
- **THEN** deja de contar en `errors` y, si era de una clase terminada, en `errorsPerClass`

#### Scenario: Periodo sin nada apuntado
- **WHEN** en el periodo no hay entradas ni clases terminadas
- **THEN** `current` tiene `errors`, `improvements` y `classes` a 0 y `errorsPerClass` y `errorsPerImprovement` a `null`

### Requirement: Sin datos de comparación
El sistema SHALL devolver `previous` y `changes` a `null` cuando el periodo de comparación no tiene ninguna entrada ni
ninguna clase terminada.

#### Scenario: Periodo de comparación vacío
- **WHEN** no hay entradas ni clases terminadas entre `compareFrom` y `compareTo`
- **THEN** `previous` es `null` y `changes` es `null`, y `current` trae sus indicadores

### Requirement: Variación de cada indicador
Cuando hay datos de comparación, el sistema SHALL devolver en `changes`, para cada indicador, la diferencia
(`difference`, valor del periodo menos valor de comparación; en la media y la proporción, entre los valores ya
redondeados) y la tendencia (`trend`):
- `errorsPerClass` y `errorsPerImprovement`: `BETTER` si la diferencia es negativa, `WORSE` si es positiva y `SAME` si
  es 0. La variación entera es `null` si alguno de los dos valores es `null`;
- `errors`: igual que la media, pero `trend` es `null` (no se juzga) si los tramos no duran lo mismo;
- `improvements` y `classes`: solo la diferencia; `trend` siempre es `null`.

#### Scenario: Media a mejor
- **WHEN** `errorsPerClass` es 3.5 en el periodo y 5.0 en el de comparación
- **THEN** `changes.errorsPerClass` es `{difference: -1.5, trend: BETTER}`

#### Scenario: Proporción igual
- **WHEN** `errorsPerImprovement` es 2.3 en los dos tramos
- **THEN** `changes.errorsPerImprovement` es `{difference: 0.0, trend: SAME}`

#### Scenario: Errores a peor con tramos iguales
- **WHEN** los dos tramos duran 10 días y hay 20 errores en el periodo y 14 en el de comparación
- **THEN** `changes.errors` es `{difference: 6, trend: WORSE}`

#### Scenario: Tramos de distinta duración
- **WHEN** el periodo dura 10 días, el de comparación 30, y los errores bajan de 20 a 14
- **THEN** `sameLength` es `false` y `changes.errors` es `{difference: -6, trend: null}`
- **AND** `changes.errorsPerClass` y `changes.errorsPerImprovement` sí traen `trend`

#### Scenario: Mejoras y clases no se juzgan
- **WHEN** hay 6 mejoras y 4 clases en el periodo y 3 mejoras y 4 clases en el de comparación
- **THEN** `changes.improvements` es `{difference: 3, trend: null}` y `changes.classes` es `{difference: 0, trend: null}`

#### Scenario: Comparación sin clases terminadas
- **WHEN** el periodo de comparación tiene entradas pero ninguna clase terminada
- **THEN** `previous.errorsPerClass` es `null` y `changes.errorsPerClass` es `null`, y el resto de variaciones sí se
  calcula

### Requirement: Parámetros del resumen
El sistema SHALL exigir `from`, `to`, `compareFrom`, `compareTo` (fechas `YYYY-MM-DD`) y `timeZone` (zona horaria IANA
de región, p. ej. `Europe/Madrid`). SHALL responder `400` en Problem Details con `code` `VALIDATION_ERROR` y el campo
afectado en `errors` si falta alguno, si una fecha no es válida, si `to` es anterior a `from` (campo `to`), si
`compareTo` es anterior a `compareFrom` (campo `compareTo`) o si `timeZone` no es una zona de región (campo `timeZone`).
Los tramos pueden solaparse y pueden incluir días futuros. Sin sesión, SHALL responder `401`.

#### Scenario: Periodo al revés
- **WHEN** se pide `from=2026-12-12` y `to=2026-12-10`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error en el campo `to`

#### Scenario: Comparación al revés
- **WHEN** se pide `compareFrom=2026-11-30` y `compareTo=2026-11-21`
- **THEN** la respuesta es `400` con un error en el campo `compareTo`

#### Scenario: Zona horaria no válida
- **WHEN** se pide `timeZone=+01:00` o `timeZone=Marte/Olympus`
- **THEN** la respuesta es `400` con un error en el campo `timeZone`

#### Scenario: Falta un parámetro
- **WHEN** se pide el resumen sin `compareFrom`
- **THEN** la respuesta es `400` con un error en el campo `compareFrom`

#### Scenario: Sin sesión
- **WHEN** se pide el resumen sin cookie de sesión
- **THEN** la respuesta es `401`

### Requirement: Evolución por semanas o por meses
El sistema SHALL responder `200` a `GET /api/metrics/evolution` con la evolución del propietario autenticado. Recibe el
periodo elegido en Métricas (`from`–`to`, días de calendario inclusivos), la granularidad (`granularity`: `WEEK` o
`MONTH`) y la zona horaria del cliente (`timeZone`). La respuesta SHALL incluir `granularity`, la serie de periodos
(`periods`) y la tendencia (`trend`). Solo SHALL contar datos del propietario autenticado.

Los periodos de la serie SHALL ser semanas de lunes a domingo (`WEEK`) o meses naturales (`MONTH`) en la zona del
cliente, ordenados del más antiguo al más reciente, y cada uno SHALL traer sus fechas completas (`period`, con `from`,
`to` y `days`). El último es el que contiene el día `to`. La serie SHALL tener como mucho 12 periodos y SHALL empezar en
el periodo de la primera actividad del propietario (su primera entrada o su primera clase) si es posterior; no SHALL
incluir nada anterior a esa actividad. Si el propietario no tiene ninguna actividad hasta el final del último periodo,
`periods` SHALL ser una lista vacía.

#### Scenario: Últimas 12 semanas
- **WHEN** el propietario, con actividad desde 2025, pide `from=2026-12-07`, `to=2026-12-10`, `granularity=WEEK` y
  `timeZone=Europe/Madrid`
- **THEN** la respuesta es `200` con 12 periodos, el primero del 21 al 27 de septiembre de 2026 y el último del 7 al 13
  de diciembre de 2026

#### Scenario: Por meses desde la primera actividad
- **WHEN** la primera entrada del propietario es del 3 de abril de 2026 y pide `from=2026-12-01`, `to=2026-12-10` y
  `granularity=MONTH`
- **THEN** la respuesta trae 9 periodos, de abril (1–30 abr) a diciembre (1–31 dic)

#### Scenario: Como mucho 12 meses
- **WHEN** el propietario tiene actividad desde 2025 y pide `to=2026-12-10` con `granularity=MONTH`
- **THEN** la respuesta trae 12 periodos, de enero a diciembre de 2026

#### Scenario: Primera actividad en una clase sin entradas
- **WHEN** lo primero que hizo el propietario fue una clase que empezó el 2 de noviembre de 2026, sin entradas, y pide
  `to=2026-12-10` con `granularity=WEEK`
- **THEN** la serie empieza en la semana del 2 al 8 de noviembre

#### Scenario: Nada apuntado
- **WHEN** el propietario no tiene entradas ni clases
- **THEN** `periods` es una lista vacía y `trend` no tiene veredicto

#### Scenario: Datos de otro propietario
- **WHEN** otro propietario tiene entradas y clases en las mismas fechas
- **THEN** no cuentan en ningún periodo ni en la primera actividad

### Requirement: Indicadores de cada periodo de la serie
Cada periodo SHALL traer en `metrics` los mismos indicadores que el resumen de un periodo, con las mismas reglas:
`errors` e `improvements` por el momento en que se apuntaron (estén en una clase terminada, en la clase en curso o sin
clase; las eliminadas no cuentan), `classes` como clases terminadas que empezaron en el periodo, `errorsPerClass` como
los errores de esas clases entre `classes` (un decimal, mitad hacia arriba; `null` si `classes` es 0) y
`errorsPerImprovement`. Cada periodo SHALL indicar además `inProgress` (`true` si contiene el día de hoy en la zona del
cliente) y `inSelection` (`true` si comparte algún día con `from`–`to`).

#### Scenario: Periodo con clase y sin errores
- **WHEN** en una semana hubo una clase terminada sin errores
- **THEN** ese periodo trae `classes` 1 y `errorsPerClass` 0.0

#### Scenario: Periodo sin clases ni registros
- **WHEN** en una semana no hubo clases ni entradas
- **THEN** ese periodo trae `errors`, `improvements` y `classes` a 0 y `errorsPerClass` a `null`

#### Scenario: Periodo sin clases pero con registros
- **WHEN** en un mes hay 3 errores y 1 mejora sin clase y ninguna clase terminada
- **THEN** ese periodo trae `errors` 3, `improvements` 1, `classes` 0 y `errorsPerClass` `null`

#### Scenario: Clase en curso
- **WHEN** hoy es 10 de diciembre de 2026 y hay una clase en curso con 3 errores y una clase terminada esta semana con
  4 errores
- **THEN** el último periodo trae `inProgress` `true`, `errors` 7, `classes` 1 y `errorsPerClass` 4.0

#### Scenario: Periodo elegido marcado
- **WHEN** se pide `from=2026-09-10`, `to=2026-12-10` y `granularity=MONTH`
- **THEN** septiembre, octubre, noviembre y diciembre traen `inSelection` `true` y los meses anteriores `false`

#### Scenario: Límites de la semana en la zona del cliente
- **WHEN** hay un error apuntado el domingo 6 de diciembre de 2026 a las 23:30 en Madrid (22:30 UTC) y se pide con
  `timeZone=Europe/Madrid` y `granularity=WEEK`
- **THEN** cuenta en la semana del 30 de noviembre al 6 de diciembre y no en la siguiente

### Requirement: Tendencia por bloques
El sistema SHALL calcular la tendencia comparando dos bloques de periodos consecutivos que acaban en el último periodo
de la serie: el reciente (las últimas 4 semanas o los últimos 3 meses, con el periodo en curso dentro) y el anterior (las
4 semanas o los 3 meses de justo antes). `trend` SHALL traer cada bloque (`recent` y `previous`) con sus fechas, sus
clases terminadas y su media (`errorsPerClass`: la suma de los errores de sus clases terminadas entre la suma de sus
clases terminadas, redondeada a un decimal; `null` sin clases), la diferencia (`difference`, reciente menos anterior
sobre los valores redondeados) y el veredicto (`trend`):
- `null` (sin veredicto, y `difference` también `null`) si alguno de los dos bloques no tiene clases terminadas;
- si la media anterior es 0: `SAME` si la reciente también es 0 y `WORSE` si no;
- si no: `SAME` si el valor absoluto de la diferencia es menor que el 10 % de la media anterior; si no, `BETTER` si la
  diferencia es negativa y `WORSE` si es positiva.

Cada periodo de la serie SHALL indicar en `block` a qué bloque pertenece (`RECENT`, `PREVIOUS` o `null` si a ninguno).

#### Scenario: A mejor por meses
- **WHEN** con `granularity=MONTH`, los últimos 3 meses suman 12 clases terminadas con 52 errores y los 3 anteriores
  11 clases con 64 errores
- **THEN** `trend.recent.errorsPerClass` es 4.3, `trend.previous.errorsPerClass` es 5.8, `difference` es -1.5 y `trend`
  es `BETTER`

#### Scenario: La media de un bloque no es la media de las medias
- **WHEN** el bloque reciente tiene una semana con 1 clase y 10 errores y otra con 3 clases y 3 errores
- **THEN** la media del bloque es 3.3 (13 errores entre 4 clases), no 5.5

#### Scenario: Diferencia menor del 10 %
- **WHEN** la media reciente es 4.6 y la anterior 5.0
- **THEN** `difference` es -0.4 y `trend` es `SAME`

#### Scenario: Diferencia del 10 % justo
- **WHEN** la media reciente es 4.5 y la anterior 5.0
- **THEN** `difference` es -0.5 y `trend` es `BETTER`

#### Scenario: Media anterior cero
- **WHEN** el bloque anterior tiene clases terminadas sin errores y el reciente tiene media 1.0
- **THEN** `trend` es `WORSE`
- **AND** si el reciente también tiene media 0.0, `trend` es `SAME`

#### Scenario: Un bloque sin clases
- **WHEN** el propietario empezó hace 5 semanas y en las semanas del bloque anterior no terminó ninguna clase
- **THEN** `trend.previous.classes` es 0, `trend.previous.errorsPerClass` es `null` y `difference` y `trend` son `null`

#### Scenario: Bloques en la serie
- **WHEN** se pide con `granularity=WEEK` una serie de 12 semanas
- **THEN** las 4 últimas traen `block` `RECENT`, las 4 anteriores `PREVIOUS` y las 4 primeras `null`

### Requirement: Comparación de cada periodo con el anterior que tuvo clases
Cada periodo con `errorsPerClass` SHALL traer en `comparison` la comparación con el periodo anterior más cercano de la
serie que tuvo clases terminadas: sus fechas (`period`), su media (`errorsPerClass`), la diferencia (`difference`,
sobre los valores redondeados) y el veredicto (`trend`) con la misma regla que la tendencia por bloques. `comparison`
SHALL ser `null` si el periodo no tiene `errorsPerClass` o si ningún periodo anterior de la serie tuvo clases
terminadas.

#### Scenario: Comparación saltando un periodo sin clases
- **WHEN** la semana del 19 de octubre tiene media 5.5, la del 12 de octubre no tuvo clases y la del 5 de octubre tuvo
  media 6.0
- **THEN** la `comparison` de la semana del 19 de octubre es con la del 5 de octubre, con `difference` -0.5 y `trend`
  `SAME`

#### Scenario: Primer periodo con clases
- **WHEN** un periodo tiene media y ningún periodo anterior de la serie tuvo clases terminadas
- **THEN** su `comparison` es `null`

#### Scenario: Periodo sin media
- **WHEN** un periodo no tiene clases terminadas
- **THEN** su `comparison` es `null`

### Requirement: Parámetros de la evolución
El sistema SHALL exigir `from` y `to` (fechas `YYYY-MM-DD`), `granularity` (`WEEK` o `MONTH`) y `timeZone` (zona
horaria IANA de región). SHALL responder `400` en Problem Details con `code` `VALIDATION_ERROR` y el campo afectado en
`errors` si falta alguno, si una fecha no es válida, si `to` es anterior a `from` (campo `to`), si `granularity` no es
`WEEK` ni `MONTH` (campo `granularity`) o si `timeZone` no es una zona de región (campo `timeZone`). El periodo puede
incluir días futuros. Sin sesión, SHALL responder `401`.

#### Scenario: Periodo al revés
- **WHEN** se pide `from=2026-12-12` y `to=2026-12-10`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y un error en el campo `to`

#### Scenario: Granularidad no válida
- **WHEN** se pide `granularity=DAY`
- **THEN** la respuesta es `400` con un error en el campo `granularity`

#### Scenario: Zona horaria no válida
- **WHEN** se pide `timeZone=+01:00`
- **THEN** la respuesta es `400` con un error en el campo `timeZone`

#### Scenario: Falta un parámetro
- **WHEN** se pide la evolución sin `granularity`
- **THEN** la respuesta es `400` con un error en el campo `granularity`

#### Scenario: Sin sesión
- **WHEN** se pide la evolución sin cookie de sesión
- **THEN** la respuesta es `401`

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
