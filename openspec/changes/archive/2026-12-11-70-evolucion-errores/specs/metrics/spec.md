## ADDED Requirements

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
