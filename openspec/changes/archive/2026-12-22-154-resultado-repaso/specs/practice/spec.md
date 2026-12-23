## Purpose

Que el estudiante vea, al terminar o abandonar un repaso y también más tarde, qué ha acertado, qué ha fallado, qué ha
dominado y qué vuelve a empezar, tal como quedó en ese repaso.

## ADDED Requirements

### Requirement: Consultar el resultado de un repaso
`GET /api/practice/tests/{id}/result` SHALL devolver `200` con el resultado de un repaso del propietario autenticado que
esté terminado (`COMPLETED`) o abandonado (`ABANDONED`) con alguna pregunta respondida:
- `id`, `status` y `finishedAt` (cuándo terminó o se abandonó);
- `questions`: las preguntas que cuentan, sin las saltadas; `answered`: las respondidas;
- `correct` (acertadas sin pista), `correctWithHint` (acertadas con pista) y `wrong` (falladas, también al ver la
  solución), que suman `answered`;
- `scorePercentage`, `perfect` y `elapsedMs`;
- `answers`: las preguntas respondidas, en el orden en que salieron en el repaso.

Un repaso con preguntas sin responder MUST NOT incluirlas en `answers`: la diferencia entre `questions` y `answered` dice
cuántas son.

#### Scenario: Repaso terminado
- **WHEN** se pide el resultado de un repaso terminado de 20 preguntas con 15 acertadas, 2 acertadas con pista y 3
  falladas
- **THEN** la respuesta es `200` con `status` `COMPLETED`, `questions` 20, `answered` 20, `correct` 15,
  `correctWithHint` 2, `wrong` 3 y 20 elementos en `answers`, en el orden del repaso

#### Scenario: Repaso abandonado
- **WHEN** se pide el resultado de un repaso de 20 preguntas abandonado con 7 respondidas, 5 de ellas bien
- **THEN** la respuesta es `200` con `status` `ABANDONED`, `questions` 20, `answered` 7, `correct` 5, `wrong` 2 y 7
  elementos en `answers`

#### Scenario: Preguntas saltadas
- **WHEN** en un repaso de 20 se saltó una pregunta porque se editó su entrada y se respondieron las otras 19
- **THEN** `questions` y `answered` son 19 y la pregunta saltada no está en `answers`

#### Scenario: Abandonado con una pregunta a medias
- **WHEN** se abandona un repaso con 7 respondidas y la octava fallada escribiendo, sin pista ni solución
- **THEN** `answered` es 7 y la octava no está en `answers`

### Requirement: Repaso sin resultado
Un repaso a medias, o abandonado sin haber respondido ninguna pregunta, SHALL responder `404` con `code`
`PRACTICE_RESULT_NOT_FOUND`. Un repaso que no existe o es de otro propietario, `404` con `code`
`PRACTICE_TEST_NOT_FOUND`. Sin sesión, `401`.

#### Scenario: Abandonado sin responder
- **WHEN** se abandona un repaso sin responder ninguna pregunta y se pide su resultado
- **THEN** la respuesta es `404` con `code` `PRACTICE_RESULT_NOT_FOUND`

#### Scenario: Repaso a medias
- **WHEN** se pide el resultado de un repaso con 7 de 20 respondidas que sigue a medias
- **THEN** la respuesta es `404` con `code` `PRACTICE_RESULT_NOT_FOUND` y el repaso sigue a medias

#### Scenario: Repaso de otro propietario
- **WHEN** se pide el resultado de un repaso terminado de otro propietario
- **THEN** la respuesta es `404` con `code` `PRACTICE_TEST_NOT_FOUND`

#### Scenario: Sin sesión
- **WHEN** se pide un resultado sin sesión
- **THEN** la respuesta es `401` con Problem Details

### Requirement: Porcentaje, repaso perfecto y tiempo
`scorePercentage` SHALL ser el porcentaje de aciertos sobre lo respondido, contando los aciertos con pista como aciertos y
redondeado al entero más próximo. `perfect` SHALL ser `true` solo si el repaso está terminado y todas sus respuestas son
aciertos sin pista. `elapsedMs` SHALL ser la suma de los tiempos de las preguntas respondidas.

#### Scenario: Con pista cuenta como acierto
- **WHEN** en un repaso de 20 hay 15 aciertos, 2 con pista y 3 fallos
- **THEN** `scorePercentage` es 85 y `perfect` es `false`

#### Scenario: Perfecto
- **WHEN** se terminan las 20 preguntas de un repaso acertándolas todas sin pista
- **THEN** `scorePercentage` es 100 y `perfect` es `true`

#### Scenario: Todo bien, con una pista
- **WHEN** se aciertan las 20 preguntas, una de ellas con pista
- **THEN** `scorePercentage` es 100 y `perfect` es `false`

#### Scenario: Abandonado con todo bien
- **WHEN** se abandona un repaso con 5 respondidas, todas acertadas sin pista
- **THEN** `scorePercentage` es 100 y `perfect` es `false`

#### Scenario: Porcentaje de un abandonado
- **WHEN** se abandona un repaso de 20 con 7 respondidas, 5 de ellas bien
- **THEN** `scorePercentage` es 71

#### Scenario: Tiempo total
- **WHEN** se respondieron dos preguntas, en 11 000 ms y 4 000 ms
- **THEN** `elapsedMs` es 15000

### Requirement: Cada pregunta del resultado
Cada elemento de `answers` SHALL traer: `questionId`; `entryId`; `entryType`; `grade` (`CORRECT`, `CORRECT_WITH_HINT` o
`WRONG`); `response`, lo que respondió el estudiante (la frase elegida, o lo que puso en cada hueco, con `""` si eligió
«nada»); `sentence`, la frase corregida completa; `changes`, lo que cambió dentro de `sentence`; y `mastered` y
`restarted`. Si falló con la pista, `response` SHALL ser lo que eligió con la pista.

#### Scenario: Hueco fallado
- **WHEN** en «Yesterday I went to the supermarket.» se eligió «have gone» para el hueco
- **THEN** su elemento tiene `grade` `WRONG`, `response` `["have gone"]`, `sentence` «Yesterday I went to the
  supermarket.» y `changes` con el rango de «went»

#### Scenario: Frase elegida mal
- **WHEN** en una pregunta «¿Cuál es correcta?» se eligió la frase original
- **THEN** `response` tiene un elemento, la frase original completa

#### Scenario: Dos huecos
- **WHEN** en una pregunta de dos huecos se respondió «have been» y «from»
- **THEN** `response` es `["have been", "from"]`

### Requirement: Lo escrito se conserva al ver la solución
Cuando el estudiante falla escribiendo y ve la solución, lo que escribió SHALL conservarse en la pregunta ya respondida, y
`response` en el resultado SHALL ser eso que escribió, no una respuesta vacía.

#### Scenario: Ver la solución
- **WHEN** se escribe «goed», la respuesta es `RETRY`, se envía `SOLUTION` y al terminar se pide el resultado
- **THEN** esa pregunta tiene `grade` `WRONG` y `response` `["goed"]`

#### Scenario: Ver la solución con dos huecos
- **WHEN** en una pregunta de dos huecos se escribe «have been» y «from» y se envía `SOLUTION`
- **THEN** `response` es `["have been", "from"]`

### Requirement: Dominadas y vuelven a empezar
`mastered` SHALL ser `true` solo si la entrada no estaba dominada antes de esa respuesta y quedó dominada con ella.
`restarted` SHALL ser `true` solo si se falló y la entrada bajó: antes estaba en el nivel 2 o superior, o dominada. Una
entrada fallada que era nueva o estaba en el nivel 1 MUST NOT marcarse como `restarted`.

#### Scenario: Dominada en este repaso
- **WHEN** se acierta sin pista una entrada en el nivel 5
- **THEN** su `mastered` es `true` y su `restarted`, `false`

#### Scenario: Ya estaba dominada
- **WHEN** se acierta sin pista una entrada que ya estaba dominada
- **THEN** su `mastered` es `false`

#### Scenario: Baja al nivel 1
- **WHEN** se falla una entrada en el nivel 2 y otra dominada
- **THEN** el `restarted` de las dos es `true`

#### Scenario: Fallada sin bajar
- **WHEN** se falla una entrada nueva y otra en el nivel 1
- **THEN** el `restarted` de las dos es `false`, y las dos cuentan en `wrong`

### Requirement: El resultado no cambia con el tiempo
El resultado SHALL ser el del momento del repaso: repasar otra vez una entrada, editarla o eliminarla MUST NOT cambiar su
respuesta, su frase, su `grade`, su `mastered` ni su `restarted`. `entryId` SHALL ser el de la entrada mientras exista y
`null` si se ha eliminado; si se deshace la eliminación, SHALL volver a traerlo.

#### Scenario: Entrada repasada después
- **WHEN** una entrada dominada en un repaso se falla en otro posterior y se pide el resultado del primero
- **THEN** su `mastered` sigue siendo `true`

#### Scenario: Entrada editada después
- **WHEN** se edita la frase corregida de una entrada ya respondida
- **THEN** `sentence` y `changes` siguen siendo los del repaso y `entryId` sigue presente

#### Scenario: Entrada eliminada después
- **WHEN** se elimina una entrada ya respondida
- **THEN** su pregunta sigue en `answers`, con su respuesta y su frase, y `entryId` es `null`

#### Scenario: Entrada borrada del todo
- **WHEN** la eliminación de esa entrada ya no se puede deshacer y se ha borrado de la base de datos
- **THEN** la respuesta sigue siendo `200`, con la misma pregunta y `entryId` `null`
