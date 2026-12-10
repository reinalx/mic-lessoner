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
