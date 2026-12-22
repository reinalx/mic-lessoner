## Purpose

Que el estudiante sepa en el apartado «Tests» qué tiene para repasar: cuántas entradas le tocan hoy, cuántas son
nuevas y cuántas ha dominado, si le toca repasar, si tiene un repaso a medias y, si está al día, cuándo es el
siguiente repaso.

## ADDED Requirements

### Requirement: Resumen de repaso
El sistema SHALL responder `200` a `GET /api/practice/summary?timeZone=<zona>` con el resumen de repaso del propietario
autenticado. La respuesta SHALL incluir, todos obligatorios:
- `totalEntries`: entradas que entran en los repasos;
- `dueEntries`: entradas para repasar hoy, que son `newEntries` + `recallEntries`;
- `newEntries`: entradas nunca practicadas;
- `recallEntries`: entradas ya practicadas a las que les toca hoy o están atrasadas, dominadas incluidas;
- `masteredEntries`: entradas dominadas, les toque hoy o no;
- `finishedClassesSinceLastPractice`: clases terminadas desde la última respuesta en un repaso (o desde la primera
  entrada, si nunca se ha respondido nada);
- `reminder`: si toca repasar;
- `nextReview`: el siguiente día de repaso y cuántas entradas tocan ese día, o `null`;
- `inProgressTest`: el repaso a medias, o `null`.

Solo SHALL contar datos del propietario autenticado.

#### Scenario: Entradas nuevas y para recordar
- **WHEN** el propietario tiene 30 entradas: 6 nunca practicadas, 12 practicadas a las que les toca hoy o antes y 12
  practicadas a las que les toca más adelante, 9 de ellas dominadas
- **THEN** la respuesta es `200` con `totalEntries` 30, `dueEntries` 18, `newEntries` 6, `recallEntries` 12 y
  `masteredEntries` 9

#### Scenario: Sin entradas
- **WHEN** el propietario no tiene ninguna entrada
- **THEN** `totalEntries`, `dueEntries`, `newEntries`, `recallEntries`, `masteredEntries` y
  `finishedClassesSinceLastPractice` son 0, `reminder` es `false` y `nextReview` e `inProgressTest` son `null`

#### Scenario: Datos de otro propietario
- **WHEN** otro propietario tiene entradas, estados de repaso, clases terminadas y un repaso a medias
- **THEN** nada de ello cuenta en el resumen del propietario autenticado

### Requirement: Qué entradas entran en los repasos
Entran en los repasos SHALL todas las entradas del propietario, de tipo error y de tipo mejora, estén completas o
pendientes de completar. Las entradas eliminadas MUST NOT contar en ninguna cifra; si se deshace la eliminación,
vuelven a contar con el estado de repaso que tenían.

#### Scenario: Errores, mejoras y pendientes
- **WHEN** el propietario tiene 3 errores completos, 2 mejoras y 1 error pendiente de completar, ninguno practicado
- **THEN** `totalEntries`, `dueEntries` y `newEntries` son 6

#### Scenario: Entrada eliminada
- **WHEN** el propietario elimina una de sus 6 entradas
- **THEN** `totalEntries` es 5 y la eliminada no cuenta en ninguna cifra

#### Scenario: Eliminación deshecha
- **WHEN** el propietario deshace la eliminación de una entrada que estaba dominada
- **THEN** vuelve a contar en `totalEntries` y en `masteredEntries`

### Requirement: Una entrada nueva está para repasar desde que se registra
Una entrada que nunca se ha practicado SHALL contar en `newEntries` y en `dueEntries` desde el momento en que se
registra, sin esperar a ningún plazo.

#### Scenario: Recién registrada
- **WHEN** el propietario registra una entrada y pide el resumen un segundo después
- **THEN** la entrada cuenta en `newEntries` y en `dueEntries`

### Requirement: Plazo de repaso según el nivel
Cada entrada practicada SHALL tener un nivel del 1 al 5 o estar dominada. SHALL volver a estar para repasar cuando se
cumplan, desde su último repaso, 1 día en el nivel 1, 3 días en el nivel 2, 7 días en el nivel 3, 14 días en el nivel
4, 30 días en el nivel 5 y 60 días si está dominada. Le toca el día (en la zona `timeZone`) en que se cumple ese plazo.
Una entrada a la que le tocó un día anterior y no se ha practicado SHALL seguir para repasar hasta que se practique.

#### Scenario: Nivel 2 antes de su plazo
- **WHEN** una entrada en el nivel 2 se repasó por última vez el 10 de diciembre de 2026 a las 18:00 en
  `Europe/Madrid` y el resumen se pide el 12 de diciembre con `timeZone=Europe/Madrid`
- **THEN** no cuenta en `dueEntries`

#### Scenario: Nivel 2 el día de su plazo
- **WHEN** la misma entrada y el resumen se pide el 13 de diciembre a las 09:00 con `timeZone=Europe/Madrid`
- **THEN** cuenta en `dueEntries` y en `recallEntries`, aunque aún no sean las 18:00

#### Scenario: Atrasada
- **WHEN** la misma entrada no se practica y el resumen se pide el 20 de diciembre
- **THEN** sigue contando en `dueEntries` y en `recallEntries`

#### Scenario: Repaso a última hora
- **WHEN** una entrada en el nivel 1 se repasó el 10 de diciembre a las 23:30 en `Europe/Madrid` y el resumen se pide
  el 11 de diciembre a las 08:00 con `timeZone=Europe/Madrid`
- **THEN** cuenta en `dueEntries`

#### Scenario: Dominada
- **WHEN** una entrada dominada se repasó por última vez hace 59 días
- **THEN** cuenta en `masteredEntries` pero no en `dueEntries`

#### Scenario: Dominada a comprobar
- **WHEN** una entrada dominada se repasó por última vez hace 60 días
- **THEN** cuenta en `masteredEntries`, en `dueEntries` y en `recallEntries`

### Requirement: Hoy es el día del dispositivo
«Hoy» SHALL ser el día de calendario del momento de la petición en la zona horaria `timeZone` que manda el cliente.

#### Scenario: El día cambia con la zona
- **WHEN** a una entrada le toca el 12 de diciembre de 2026 a las 00:30 de Madrid (el 11 a las 23:30 de Londres) y el
  resumen se pide el 11 de diciembre a las 23:45 de Madrid
- **THEN** con `timeZone=Europe/Madrid` no cuenta en `dueEntries` y con `timeZone=Europe/London` sí

### Requirement: Toca repasar
`reminder` SHALL ser `true` solo cuando se cumplen las tres condiciones: `finishedClassesSinceLastPractice` es 2 o más,
`dueEntries` es mayor que 0 y no hay ninguna clase en curso. Una clase SHALL contar en
`finishedClassesSinceLastPractice` si terminó después de la última respuesta en un repaso, terminado, abandonado o a
medias; si nunca se ha respondido nada, si terminó después de que se registrara la primera de las entradas que entran en
los repasos.

#### Scenario: Dos clases sin repasar
- **WHEN** la última respuesta en un repaso fue el lunes, después se han terminado dos clases, hay 18 para repasar y no
  hay clase en curso
- **THEN** `finishedClassesSinceLastPractice` es 2 y `reminder` es `true`

#### Scenario: Una sola clase
- **WHEN** desde la última respuesta se ha terminado una clase y hay 18 para repasar
- **THEN** `finishedClassesSinceLastPractice` es 1 y `reminder` es `false`

#### Scenario: Nada para repasar
- **WHEN** desde la última respuesta se han terminado tres clases y `dueEntries` es 0
- **THEN** `finishedClassesSinceLastPractice` es 3 y `reminder` es `false`

#### Scenario: Con una clase en curso
- **WHEN** desde la última respuesta se han terminado dos clases, hay 18 para repasar y hay una clase en curso
- **THEN** `finishedClassesSinceLastPractice` es 2 y `reminder` es `false`

#### Scenario: Nunca se ha repasado
- **WHEN** nunca se ha respondido nada en un repaso, la primera entrada se registró durante una clase que terminó
  después y luego se ha terminado otra clase
- **THEN** `finishedClassesSinceLastPractice` es 2 y `reminder` es `true`

#### Scenario: Clases anteriores a la primera entrada
- **WHEN** nunca se ha respondido nada y las cinco clases terminadas terminaron antes de registrar la primera entrada
- **THEN** `finishedClassesSinceLastPractice` es 0 y `reminder` es `false`

#### Scenario: Responder quita el aviso
- **WHEN** `reminder` era `true` y se responde una pregunta de un repaso
- **THEN** `finishedClassesSinceLastPractice` vuelve a 0 y `reminder` es `false`

### Requirement: Repaso a medias
Si el propietario tiene un repaso sin terminar ni abandonar, `inProgressTest` SHALL incluir su `id`, `answered`
(preguntas respondidas) y `questions` (preguntas del repaso). Si no lo tiene, `inProgressTest` SHALL ser `null`. Las
cifras de entradas no cambian por tener un repaso a medias: las entradas del repaso que aún no se han respondido siguen
contando como antes.

#### Scenario: Siete de veinte
- **WHEN** el propietario tiene un repaso de 20 preguntas con 7 respondidas
- **THEN** `inProgressTest` es `{id, answered: 7, questions: 20}`

#### Scenario: Repaso terminado o abandonado
- **WHEN** el último repaso del propietario está terminado o abandonado
- **THEN** `inProgressTest` es `null`

### Requirement: Siguiente repaso
Cuando el propietario tiene entradas y no hay nada para repasar hoy, `nextReview` SHALL incluir `date` (el primer día
posterior a hoy, en la zona `timeZone`, en el que le toca a alguna entrada) y `entries` (cuántas entradas tocan ese
día). En cualquier otro caso, `nextReview` SHALL ser `null`.

#### Scenario: Al día
- **WHEN** el martes 15 de diciembre de 2026 no hay nada para repasar, a 5 entradas les toca el jueves 17 y a 3 el
  sábado 19
- **THEN** `nextReview` es `{date: 2026-12-17, entries: 5}`

#### Scenario: Con algo para hoy
- **WHEN** hay 1 entrada para repasar hoy
- **THEN** `nextReview` es `null`

### Requirement: Parámetros del resumen de repaso
`timeZone` SHALL ser obligatorio y una zona IANA de región (p. ej. `Europe/Madrid`). Si falta o no es válida, el
sistema SHALL responder `400` con Problem Details, `code` `VALIDATION_ERROR` y el campo `timeZone` en `errors`, sin
calcular el resumen.

#### Scenario: Sin zona
- **WHEN** se pide `GET /api/practice/summary` sin `timeZone`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el campo `timeZone`

#### Scenario: Zona no válida
- **WHEN** se pide con `timeZone=Mars/Olympus` o con un desfase como `timeZone=+01:00`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el campo `timeZone`

### Requirement: Acceso protegido al resumen de repaso
`GET /api/practice/summary` SHALL exigir una sesión iniciada.

#### Scenario: Sin sesión
- **WHEN** se pide el resumen sin sesión
- **THEN** la respuesta es `401` con Problem Details
