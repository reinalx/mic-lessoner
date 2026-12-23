## Purpose

Que el estudiante vea en «Tests» cómo va: cuántas entradas tiene en cada nivel y dominadas, qué porcentaje acierta en sus
últimos repasos, cuáles se le resisten y qué repasos ha hecho.

## ADDED Requirements

### Requirement: Progreso de los repasos
`GET /api/practice/progress` SHALL devolver `200` con el progreso del propietario autenticado. Todos los campos son
obligatorios:
- `newEntries`: las entradas nuevas; `levels`: siempre los cinco niveles, del 1 al 5, con cuántas entradas sin dominar hay
  en cada uno (`{level, entries}`, 0 si no hay ninguna); `masteredEntries`: las dominadas;
- `results`: el resumen de los últimos repasos completos, o `null`;
- `strugglingEntries`: cuántas entradas se resisten; `topStruggling`: las 3 primeras de esa lista;
- `finishedTests`: cuántos repasos anteriores hay, completos e incompletos; `lastTests`: los 3 más recientes.

Cada entrada SHALL contar una sola vez: `newEntries`, los cinco niveles y `masteredEntries` suman las entradas del
propietario. Las eliminadas MUST NOT contar ni salir; al deshacer la eliminación SHALL volver con su nivel, sus aciertos y
sus fallos.

#### Scenario: Reparto por niveles
- **WHEN** hay 6 entradas nuevas, 8 en el nivel 1, ninguna en el nivel 5 y 9 dominadas
- **THEN** la respuesta trae `newEntries` 6, `levels` con cinco elementos (`{level: 1, entries: 8}` el primero y
  `{level: 5, entries: 0}` el último) y `masteredEntries` 9

#### Scenario: Sin ningún repaso
- **WHEN** el propietario tiene 3 entradas y ningún repaso
- **THEN** `newEntries` es 3, los cinco niveles y `masteredEntries` son 0, `results` es `null`, y `topStruggling` y
  `lastTests` están vacías con sus totales a 0

#### Scenario: Entrada eliminada
- **WHEN** se elimina una entrada dominada y después se deshace
- **THEN** `masteredEntries` baja en 1 y luego vuelve a su valor

### Requirement: Resumen de los últimos repasos completos
`results` SHALL calcularse con los últimos 10 repasos completos (`COMPLETED`), o con los que haya si son menos:
- `completedTests`: cuántos repasos completos hay en total, no solo los 10;
- `scorePercentage`: el porcentaje de aciertos sobre todas las preguntas respondidas de esos repasos, sumadas, redondeado al
  entero más cercano; un acierto con pista cuenta como acierto;
- `tests`: esos repasos, del más antiguo al más reciente.

Con menos de 2 repasos completos, `results` SHALL ser `null`. Los incompletos MUST NOT contar en ninguna de las tres cifras.

#### Scenario: Sobre todas las preguntas
- **WHEN** hay dos repasos completos: uno con 10 aciertos de 10 y otro con 5 aciertos de 20
- **THEN** `scorePercentage` es 50 (15 de 30) y no 63, la media de sus porcentajes

#### Scenario: Más de diez
- **WHEN** hay 12 repasos completos y 2 incompletos
- **THEN** `completedTests` es 12 y `tests` trae los 10 completos más recientes, el último de ellos al final

#### Scenario: Un solo repaso completo
- **WHEN** hay un repaso completo y otro incompleto
- **THEN** `results` es `null` y `lastTests` trae los dos

### Requirement: Repasos anteriores
`GET /api/practice/tests?timeZone=<zona>&page=<n>&size=<n>` SHALL devolver `200` con los repasos del propietario terminados
(`COMPLETED`) o abandonados (`ABANDONED`) con alguna pregunta respondida, por páginas y del más reciente al más antiguo según
cuándo terminaron o se abandonaron. Cada uno trae:
- `id`, `status` y `finishedAt`;
- `questions`, las preguntas que cuentan, sin las saltadas, y `answered`, las respondidas;
- `scorePercentage` y `elapsedMs`, los mismos valores que da su resultado en `GET /api/practice/tests/{id}/result`.

La respuesta SHALL incluir `page`, `size`, `totalElements`, `totalPages`, `abandonedTests` (cuántos de todos ellos están
abandonados) y `months`: un elemento `{month, testCount}` por cada mes con algún repaso en la página, del más reciente al
más antiguo, con todos los del mes en la zona `timeZone`, estén o no en la página.

Un repaso a medias, o abandonado sin responder nada, MUST NOT salir ni contar. Editar o eliminar una entrada MUST NOT cambiar
los repasos anteriores.

#### Scenario: Orden y totales
- **WHEN** hay 12 repasos completos y 2 abandonados con respuestas, y se piden con `size` 5
- **THEN** llegan los 5 más recientes, `totalElements` 14, `totalPages` 3 y `abandonedTests` 2

#### Scenario: Incompleto
- **WHEN** se abandonó un repaso de 20 preguntas con 7 respondidas, 5 de ellas acertadas
- **THEN** sale con `status` `ABANDONED`, `questions` 20, `answered` 7 y `scorePercentage` 71

#### Scenario: Igual que su resultado
- **WHEN** se compara un repaso de la lista con su `GET /api/practice/tests/{id}/result`
- **THEN** `status`, `finishedAt`, `questions`, `answered`, `scorePercentage` y `elapsedMs` coinciden

#### Scenario: Mes en la zona del dispositivo
- **WHEN** un repaso terminó el 30 de noviembre a las 23:30 UTC y se pide con `timeZone=Europe/Madrid`
- **THEN** cuenta en el mes `2026-12`

#### Scenario: Mes partido entre páginas
- **WHEN** diciembre tiene 5 repasos y la primera página solo trae 3 de ellos
- **THEN** `months` trae `{month: "2026-12", testCount: 5}`

#### Scenario: Repasos que no salen
- **WHEN** hay un repaso a medias y otro abandonado sin responder ninguna
- **THEN** ninguno de los dos sale ni cuenta en `totalElements`

#### Scenario: Entrada eliminada
- **WHEN** se elimina una entrada que se respondió en un repaso anterior
- **THEN** ese repaso sigue igual en la lista

### Requirement: Entradas que se resisten
Una entrada se resiste cuando se ha fallado al menos 2 veces en repasos desde que se registró o desde la última vez que se
editó su frase original o la corregida, su nivel es 1, 2 o 3 y no está dominada. Cuenta también el fallo de una entrada nueva
o que ya estaba en el nivel 1. Al llegar al nivel 4 SHALL dejar de resistirse; si se vuelve a fallar, SHALL volver.

`GET /api/practice/entries?filter=STRUGGLING` SHALL devolverlas por páginas, de más a menos fallos; con los mismos fallos,
primero la repasada más recientemente. `topStruggling` y `strugglingEntries` del progreso SHALL usar la misma regla y el
mismo orden.

#### Scenario: Fallada dos veces sin salir del nivel 1
- **WHEN** se falla dos veces una entrada que siempre ha estado en el nivel 1
- **THEN** se resiste, con `wrongAnswers` 2

#### Scenario: Un solo fallo
- **WHEN** se ha fallado una entrada una sola vez
- **THEN** no se resiste

#### Scenario: Llega al nivel 4 y se falla
- **WHEN** una entrada con 3 fallos sube del nivel 3 al 4 y en otro repaso se falla
- **THEN** sale de la lista al llegar al nivel 4 y vuelve al fallarla, con 4 fallos

#### Scenario: De más a menos fallos
- **WHEN** se resisten tres entradas con 2, 5 y 3 fallos
- **THEN** llegan en el orden 5, 3 y 2

#### Scenario: Frase editada
- **WHEN** se edita la frase corregida de una entrada que se resiste
- **THEN** deja de resistirse y cuenta como nueva

### Requirement: Entradas dominadas
`GET /api/practice/entries?filter=MASTERED` SHALL devolver por páginas las entradas dominadas, de la dominada más
recientemente a la más antigua. `masteredAt` SHALL ser el momento en que quedó dominada; acertarla de nuevo, también con
pista, MUST NOT cambiarlo. Fallarla SHALL sacarla de la lista; si vuelve a dominarse, `masteredAt` SHALL ser el de la última
vez.

#### Scenario: Orden
- **WHEN** se dominó una entrada el 2 de diciembre y otra el 16
- **THEN** la del 16 llega primero

#### Scenario: Comprobación a los 60 días
- **WHEN** una dominada el 16 de diciembre se acierta en su repaso del 14 de febrero
- **THEN** sigue en la lista con `masteredAt` del 16 de diciembre y `dueAt` 60 días después de ese repaso

#### Scenario: Dominada fallada
- **WHEN** se falla una entrada dominada
- **THEN** sale de la lista y su `review` trae `mastered` `false`, `level` 1 y `masteredAt` `null`

### Requirement: Datos de cada entrada en las listas de repaso
Cada entrada de `GET /api/practice/entries`, y de `topStruggling`, SHALL traer `entryId`, `sentence` (su frase corregida),
`changes` (los tramos de `sentence` que cambian respecto a la original, igual que en el resultado de un repaso; puede ir
vacío) y `review`, con la misma forma y los mismos valores que en `GET /api/entries/{id}`:
- `level`, de 1 a 5, y `mastered`; una dominada trae `level` 5;
- `dueAt`: cuándo le toca, que puede haber pasado ya; `masteredAt`: desde cuándo está dominada, o `null`;
- `correctAnswers`: cuántas veces se ha acertado, con o sin pista; `wrongAnswers`: cuántas se ha fallado, también al ver la
  solución.

Cada respuesta definitiva SHALL sumar en ese momento, aunque el repaso se deje a medias o se abandone. Editar la frase
original o la corregida SHALL dejar la entrada como nueva y poner los dos contadores a cero; editar lo demás, no. Las
respuestas anteriores a esta versión SHALL contar igual.

#### Scenario: Aciertos y fallos
- **WHEN** una entrada se falla, se acierta con pista y se acierta sin ella
- **THEN** su `review` trae `level` 2, `correctAnswers` 2 y `wrongAnswers` 1

#### Scenario: Lo cambiado en la frase
- **WHEN** la entrada es «I have 30 years» → «I am 30 years old»
- **THEN** `sentence` es «I am 30 years old» y `changes` marca «am» y «old»

#### Scenario: Repaso abandonado
- **WHEN** se falla una entrada y después se abandona el repaso
- **THEN** su `wrongAnswers` sube en 1

#### Scenario: Respuestas anteriores
- **WHEN** antes de publicar esta versión una entrada se acertó 3 veces y después se editó su frase corregida y se acertó 1
- **THEN** su `review` trae `correctAnswers` 1

### Requirement: Parámetros de las listas de repaso
`page` SHALL empezar en 0 (por defecto, 0) y `size` SHALL ir de 1 a 50 (por defecto, 20). Una página más allá de la última
SHALL llegar vacía con los totales correctos. `timeZone`, en los repasos anteriores, y `filter`, en las entradas, SHALL ser
obligatorios. Un valor que falta o no vale SHALL dar `400` con Problem Details.

#### Scenario: Zona que no existe
- **WHEN** se piden los repasos anteriores con `timeZone=Europa/Madrid`
- **THEN** la respuesta es `400`

#### Scenario: Filtro desconocido
- **WHEN** se pide `GET /api/practice/entries?filter=ALL`, o sin `filter`
- **THEN** la respuesta es `400`

#### Scenario: Página vacía
- **WHEN** hay 7 entradas que se resisten y se pide `page=3`
- **THEN** `items` llega vacía y `totalElements` es 7

### Requirement: Acceso protegido al progreso y a las listas de repaso
Las tres consultas SHALL exigir una sesión válida (`401` si no la hay), SHALL usar solo los datos del propietario autenticado
y MUST NOT cambiar nada.

#### Scenario: Sin sesión
- **WHEN** se pide cualquiera de las tres sin sesión
- **THEN** la respuesta es `401`

#### Scenario: Datos de otro propietario
- **WHEN** otro propietario tiene entradas dominadas y repasos terminados
- **THEN** no salen ni cuentan en ninguna de las tres
