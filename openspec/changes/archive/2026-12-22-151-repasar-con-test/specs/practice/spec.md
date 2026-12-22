## Purpose

Que el estudiante repase sus errores y mejoras con un test preparado al momento a partir de sus propias frases: cada
respuesta se corrige y cuenta al instante, y mueve el nivel de la entrada hasta dominarla.

## ADDED Requirements

### Requirement: Preparar un repaso
`POST /api/practice/tests` con `{timeZone}` SHALL preparar un repaso del propietario autenticado con hasta 20 de sus
entradas para repasar (las mismas que cuenta `dueEntries` en el resumen, con «hoy» en la zona `timeZone`) y responder
`201` con el repaso (`PracticeTest`): `id`, `status` `IN_PROGRESS`, `startedAt`, `questions` (preguntas), `answered` 0
y `currentQuestion` (la primera pregunta). Cada entrada SHALL salir como mucho en una pregunta del repaso. Si el
propietario ya tiene un repaso a medias, SHALL responder `200` con ese repaso, sin preparar otro: solo puede haber un
repaso a medias por propietario. Si no hay nada para repasar, SHALL responder `409` con `code` `NOTHING_TO_PRACTICE`.
`timeZone` SHALL ser una zona IANA de región; si falta o no es válida, `400` con `code` `VALIDATION_ERROR` y el campo
`timeZone`.

#### Scenario: Más de 20 para repasar
- **WHEN** el propietario tiene 45 entradas para repasar y ningún repaso a medias, y pide preparar un repaso
- **THEN** la respuesta es `201` con `questions` 20, `answered` 0, 20 entradas distintas y la primera pregunta en
  `currentQuestion`; las otras 25 siguen para repasar

#### Scenario: Menos de 20
- **WHEN** el propietario tiene 6 entradas para repasar
- **THEN** el repaso tiene 6 preguntas

#### Scenario: Repaso a medias
- **WHEN** el propietario tiene un repaso con 7 de 20 respondidas y pide preparar otro
- **THEN** la respuesta es `200` con ese repaso, `answered` 7 y la pregunta 8 en `currentQuestion`

#### Scenario: Nada para repasar
- **WHEN** el propietario no tiene entradas para repasar ni repaso a medias
- **THEN** la respuesta es `409` con `code` `NOTHING_TO_PRACTICE` y no se crea ningún repaso

#### Scenario: Dos peticiones a la vez
- **WHEN** llegan a la vez dos peticiones de preparar un repaso del mismo propietario
- **THEN** las dos devuelven el mismo repaso y solo existe uno a medias

### Requirement: Qué entradas entran y en qué orden
Las preguntas del repaso SHALL salir en este orden, hasta 20:
1. Las entradas ya practicadas a las que les toca hoy o están atrasadas: primero las que llevan más días esperando
   (días entre el día en que les tocaba y hoy, en `timeZone`); a igualdad, las que más veces se han fallado; a igualdad,
   la que tocaba antes.
2. Después, las nuevas: primero las que tienen la etiqueta con más errores registrados en los últimos 30 días (entradas
   de tipo error con esa etiqueta); a igualdad, la registrada antes. Las nuevas sin etiquetas, o cuyas etiquetas no
   tienen errores en ese plazo, van detrás.

Una entrada cuya frase original y corregida son idénticas MUST NOT entrar en un repaso.

#### Scenario: Las que más esperan, primero
- **WHEN** una entrada atrasada 3 días, otra a la que le toca hoy y una nueva están para repasar
- **THEN** el repaso pregunta primero por la atrasada, después por la de hoy y al final por la nueva

#### Scenario: Las más falladas, antes
- **WHEN** dos entradas llevan los mismos días esperando y una se ha fallado 4 veces y la otra 1
- **THEN** la de 4 fallos sale antes

#### Scenario: Nuevas por sus etiquetas
- **WHEN** en los últimos 30 días hay 9 errores con «Tiempos verbales» y 2 con «Preposiciones», y hay una entrada nueva
  con cada etiqueta, registrada antes la de «Preposiciones»
- **THEN** la nueva de «Tiempos verbales» sale antes

#### Scenario: Las practicadas llenan el repaso
- **WHEN** hay 22 entradas practicadas para repasar y 5 nuevas
- **THEN** el repaso tiene 20 preguntas, todas de entradas practicadas, y las nuevas esperan al siguiente

### Requirement: Tipo de ejercicio de cada entrada
Cada pregunta SHALL ser de uno de dos tipos, que se decide al preparar el repaso comparando palabra a palabra la frase
original con la corregida (sin distinguir mayúsculas ni el tipo de apóstrofo; los signos de puntuación no cuentan como
palabras). Cada tramo seguido de palabras distintas es una parte cambiada.
- **Completa el hueco** (`FILL_GAP`) si cambiaron una o dos partes, cada una tiene palabras en la frase corregida (no
  era solo una palabra que sobraba) y lo cambiado no supera la mitad de las palabras de la frase original ni de la
  corregida. Cada parte cambiada es un hueco en la frase corregida, en su sitio.
- **¿Cuál es correcta?** (`CHOOSE_CORRECT`) en cualquier otro caso: las dos frases, la original y la corregida, en
  orden aleatorio.

El ejercicio SHALL indicar el tipo de la entrada (`entryType`: `ERROR` o `IMPROVEMENT`) para que la pregunta de una
mejora sea «¿Cuál suena más natural?». El ejercicio de cada pregunta SHALL guardarse al preparar el repaso y MUST NOT
cambiar después aunque cambie la entrada.

#### Scenario: Una parte cambiada
- **WHEN** la original es «Yesterday I have gone to the supermarket.» y la corregida «Yesterday I went to the
  supermarket.»
- **THEN** la pregunta es `FILL_GAP` con un hueco: `parts` es `["Yesterday I ", " to the supermarket."]` y la respuesta
  correcta del hueco es «went»

#### Scenario: Dos partes cambiadas
- **WHEN** la original es «I am living here from 2019.» y la corregida «I have been living here since 2019.»
- **THEN** la pregunta es `FILL_GAP` con dos huecos, cuyas respuestas son «have been» y «since»

#### Scenario: Faltaba una palabra
- **WHEN** la original es «I listen music every day.» y la corregida «I listen to music every day.»
- **THEN** la pregunta es `FILL_GAP` con un hueco cuya respuesta es «to»

#### Scenario: Sobraba una palabra
- **WHEN** la original es «I am agree with you.» y la corregida «I agree with you.»
- **THEN** la pregunta es `CHOOSE_CORRECT` con las dos frases

#### Scenario: Más de dos partes
- **WHEN** entre la original y la corregida cambiaron tres partes
- **THEN** la pregunta es `CHOOSE_CORRECT`

#### Scenario: Cambió más de la mitad
- **WHEN** la original es «It was raining cats and dogs.» y la corregida «It poured.»
- **THEN** la pregunta es `CHOOSE_CORRECT`

#### Scenario: Solo mayúsculas o puntuación
- **WHEN** la original es «i think so» y la corregida «I think so.»
- **THEN** la pregunta es `CHOOSE_CORRECT`

#### Scenario: Mejora
- **WHEN** la entrada es una mejora y su pregunta es `CHOOSE_CORRECT`
- **THEN** `entryType` es `IMPROVEMENT`

### Requirement: Opciones de un hueco
Cada hueco SHALL tener sus opciones, en orden aleatorio fijado al preparar el repaso: la respuesta correcta, lo que dijo
el estudiante en esa parte (la cadena vacía `""` si le faltaba la palabra, que la SPA muestra como «(nada)») y, si
existe, el fragmento erróneo de otra de sus entradas vivas con alguna etiqueta en común, distinto de las otras dos
opciones (sin distinguir mayúsculas). Con dos huecos, cada uno SHALL tener sus propias opciones.

#### Scenario: Tres opciones
- **WHEN** la entrada «Yesterday I have gone to the supermarket.» tiene la etiqueta «Tiempos verbales» y otra entrada
  con esa etiqueta dice «did go» donde debía decir «went»
- **THEN** el hueco tiene las opciones «went», «have gone» y «did go», en orden aleatorio

#### Scenario: Sin otra entrada
- **WHEN** ninguna otra entrada comparte etiqueta con la de la pregunta
- **THEN** el hueco tiene dos opciones: la correcta y lo que dijo el estudiante

#### Scenario: Me faltaba la palabra
- **WHEN** la respuesta del hueco es «to» y la original no tenía nada en ese sitio
- **THEN** entre las opciones están «to» y `""`

### Requirement: Opciones o escribir según el nivel
Un hueco SHALL completarse con opciones (`mode` `CHOICE`) o escribiendo (`mode` `WRITE`), según el estado de la entrada
al preparar el repaso:
- escribiendo, si está en el nivel 3 o superior o dominada;
- escribiendo desde el nivel 2, si tiene alguna de las 3 etiquetas con más errores registrados en los últimos 30 días;
- con opciones, en otro caso (una entrada nueva cuenta como nivel 1);
- con opciones, siempre, mientras la entrada se esté recuperando: tras fallar dos veces seguidas escribiendo, hasta
  acertarla dos veces con opciones.

Escribiendo, las opciones del hueco MUST NOT enviarse hasta que el estudiante falle (son la pista).

#### Scenario: Nivel 2
- **WHEN** una entrada en el nivel 2 sin ninguna de las 3 etiquetas con más errores entra en un repaso
- **THEN** su hueco es con opciones

#### Scenario: Nivel 2 de una etiqueta con muchos errores
- **WHEN** la entrada en el nivel 2 tiene «Tiempos verbales», que es una de las 3 etiquetas con más errores de los
  últimos 30 días
- **THEN** su hueco es escribiendo y `gaps[].options` es `null`

#### Scenario: Nivel 3
- **WHEN** una entrada en el nivel 3 entra en un repaso
- **THEN** su hueco es escribiendo

#### Scenario: Dos fallos seguidos escribiendo
- **WHEN** una entrada en el nivel 3 se ha fallado escribiendo (con pista) en sus dos últimos repasos
- **THEN** en el siguiente su hueco es con opciones, y vuelve a ser escribiendo cuando la ha acertado dos veces

### Requirement: Responder una pregunta
`POST /api/practice/tests/{id}/questions/{questionId}/answers` con `{step, response, elapsedMs}` SHALL corregir la
respuesta a la pregunta actual del repaso y guardarla en ese momento. `step` SHALL ser:
- `CHOOSE`: elegir; en `CHOOSE_CORRECT`, `response` es la frase elegida; en un hueco con opciones, una opción por hueco;
- `WRITE`: escribir; `response` es lo escrito en cada hueco;
- `HINT`: tras fallar escribiendo, responder con las opciones; una opción por hueco;
- `SOLUTION`: tras fallar escribiendo, ver la solución; `response` vacío.

La respuesta (`PracticeAnswerResult`) SHALL incluir `outcome`, la `response` que cuenta, la corrección (`correction`:
la frase corregida completa en `sentence`, lo que cambió en `changes`, la respuesta correcta en `answer` y la
explicación de la entrada en `explanation`, o `null` si no tiene) y el repaso actualizado en `test`. `outcome` SHALL
ser:
- `CORRECT`: acertó sin pista;
- `CORRECT_WITH_HINT`: acertó con la pista;
- `WRONG`: falló, con opciones, con la pista o al ver la solución;
- `RETRY`: falló escribiendo y aún puede pedir la pista o ver la solución; `correction` es `null` y la pregunta sigue
  siendo la actual, en estado `WRITE_FAILED`, con lo escrito en `writtenAttempt` y las opciones de sus huecos.

Con dos huecos, la respuesta SHALL ser correcta solo si lo son los dos. Un `step` que no corresponde al ejercicio o al
estado de la pregunta, o una `response` con un número de elementos distinto del de huecos o con una opción que no se
ofreció, SHALL responder `400` con `code` `INVALID_PRACTICE_ANSWER` sin guardar nada.

#### Scenario: Acierto eligiendo
- **WHEN** en la pregunta 3 de 20, `CHOOSE_CORRECT`, se elige la frase corregida
- **THEN** la respuesta es `200` con `outcome` `CORRECT`, `correction` con la frase corregida y lo que cambió, y `test`
  con `answered` 3 y la pregunta 4 en `currentQuestion`

#### Scenario: Fallo con opciones
- **WHEN** en un hueco con opciones se elige lo que dijo el estudiante
- **THEN** `outcome` es `WRONG` y `correction` trae la frase corregida, la respuesta correcta y la explicación

#### Scenario: Fallo escribiendo
- **WHEN** en un hueco escribiendo se escribe «goed» y la respuesta es «went»
- **THEN** `outcome` es `RETRY`, `correction` es `null`, `answered` no cambia y `currentQuestion` es la misma pregunta
  en estado `WRITE_FAILED`, con `writtenAttempt` `["goed"]` y las opciones del hueco

#### Scenario: Pista acertada
- **WHEN** tras el `RETRY` se pide la pista y se elige «went»
- **THEN** `outcome` es `CORRECT_WITH_HINT` y la pregunta queda respondida

#### Scenario: Ver la solución
- **WHEN** tras el `RETRY` se envía `SOLUTION`
- **THEN** `outcome` es `WRONG`, con la corrección completa, y la pregunta queda respondida

#### Scenario: Dos huecos, uno mal
- **WHEN** en una pregunta de dos huecos se acierta el primero y se falla el segundo
- **THEN** la respuesta cuenta como fallada

#### Scenario: Paso que no toca
- **WHEN** se envía `HINT` a una pregunta que no se ha fallado escribiendo, o `WRITE` a un hueco con opciones
- **THEN** la respuesta es `400` con `code` `INVALID_PRACTICE_ANSWER` y la pregunta no cambia

### Requirement: Tolerancias al escribir
Al corregir lo escrito en un hueco, MUST NOT contar las mayúsculas, los espacios de más, la puntuación del final, el
tipo de apóstrofo (`'`, `’`, `‘`, `` ` ``, `´`) ni las contracciones: una forma contraída SHALL ser igual a su forma
larga (`I'm` = `I am`, `don't` = `do not`, `can't` = `cannot` = `can not`, `won't` = `will not`, `'re` = `are`, `'ve` =
`have`, `'ll` = `will`); `'s` SHALL valer por `is` o `has`, y `'d` por `would` o `had`.

#### Scenario: Mayúsculas y punto
- **WHEN** la respuesta es «went» y se escribe «Went.»
- **THEN** cuenta como acierto

#### Scenario: Contracción
- **WHEN** la respuesta es «I am» y se escribe «I’m»
- **THEN** cuenta como acierto

#### Scenario: Otra palabra
- **WHEN** la respuesta es «went» y se escribe «gone»
- **THEN** cuenta como fallo

### Requirement: Nivel de la entrada tras responder
Cada respuesta definitiva SHALL actualizar en ese momento el estado de repaso de la entrada (nivel, dominada, último y
próximo repaso, con los plazos de la capacidad `practice`), que pasa a existir si era nueva (nueva = nivel 1):
- acertar sin pista: sube un nivel; en el nivel 5, la entrada queda dominada; dominada, sigue dominada;
- acertar con pista: se queda en su nivel (y dominada, si lo estaba);
- fallar, también al ver la solución: vuelve al nivel 1, deja de estar dominada y suma un fallo.

El último repaso SHALL ser el momento de la respuesta. La respuesta `RETRY` MUST NOT cambiar el estado de la entrada.

#### Scenario: Nueva acertada
- **WHEN** se acierta sin pista una entrada nueva
- **THEN** queda en el nivel 2 y vuelve a tocar 3 días después

#### Scenario: Nivel 5 acertado
- **WHEN** se acierta sin pista una entrada en el nivel 5
- **THEN** queda dominada y vuelve a tocar 60 días después

#### Scenario: Con pista
- **WHEN** se acierta con pista una entrada en el nivel 3
- **THEN** sigue en el nivel 3 y vuelve a tocar 7 días después

#### Scenario: Dominada fallada
- **WHEN** se falla una entrada dominada
- **THEN** vuelve al nivel 1, deja de contar como dominada y vuelve a tocar al día siguiente

### Requirement: Lo respondido cuenta al momento
Cada respuesta definitiva SHALL guardar en la pregunta lo respondido, si fue acierto, si usó la pista, el tiempo que
tardó (la suma de `elapsedMs` de sus pasos, en milisegundos, entre 0 y 3 600 000 por paso) y el nivel de la entrada
antes y después. `answered` SHALL contar las preguntas respondidas y la última respuesta del repaso SHALL ser ese
momento. Salir del repaso sin abandonarlo MUST NOT perder nada de lo respondido.

#### Scenario: Salir a mitad
- **WHEN** se responden 7 preguntas y se deja de usar la app
- **THEN** el resumen de Tests trae el repaso a medias con `answered` 7, y las 7 entradas ya tienen su nivel nuevo

#### Scenario: Tiempo con pista
- **WHEN** se tardan 8 000 ms en escribir mal y 3 000 ms en acertar con la pista
- **THEN** la pregunta guarda 11 000 ms

### Requirement: Se responde en orden
Solo SHALL poder responderse la pregunta actual: la primera del repaso sin respuesta definitiva que no se ha saltado.
Responder otra pregunta sin respuesta definitiva SHALL dar `409` con `code` `PRACTICE_QUESTION_UNAVAILABLE`. Una
pregunta que no es del repaso SHALL dar `404` con `code` `PRACTICE_QUESTION_NOT_FOUND`.

#### Scenario: Pregunta siguiente
- **WHEN** la pregunta actual es la 4 y se responde la 6
- **THEN** la respuesta es `409` con `code` `PRACTICE_QUESTION_UNAVAILABLE`

### Requirement: Reintentar una respuesta
Si una pregunta ya tiene respuesta para ese paso (la respuesta se guardó pero no llegó al cliente), volver a enviarla
SHALL responder `200` con el resultado guardado, sin cambiar nada: ni el nivel de la entrada, ni el tiempo, ni el
progreso. Lo mismo SHALL valer para un `WRITE` repetido en una pregunta en `WRITE_FAILED`.

#### Scenario: Respuesta repetida
- **WHEN** se acierta la pregunta 5 y se vuelve a enviar la misma respuesta
- **THEN** la respuesta es `200` con el mismo `outcome` y la misma corrección, la entrada sube un solo nivel y
  `answered` es 5

#### Scenario: Última respuesta repetida
- **WHEN** se responde la última pregunta, el repaso termina y se vuelve a enviar esa respuesta
- **THEN** la respuesta es `200` con el resultado guardado y el repaso `COMPLETED`

### Requirement: Terminar el repaso
Al responder la última pregunta, el repaso SHALL quedar terminado (`status` `COMPLETED`, sin `currentQuestion`) y dejar
de estar a medias. Responder una pregunta sin respuesta definitiva de un repaso terminado o abandonado SHALL dar `409`
con `code` `PRACTICE_TEST_FINISHED`.

#### Scenario: Última pregunta
- **WHEN** se responde la pregunta 20 de 20
- **THEN** `test.status` es `COMPLETED`, `answered` es 20, `currentQuestion` es `null` y el resumen ya no trae repaso a
  medias

### Requirement: Consultar un repaso
`GET /api/practice/tests/{id}` SHALL devolver `200` con el repaso del propietario autenticado, esté a medias, terminado
o abandonado, con su progreso y, si está a medias, su pregunta actual. Un repaso que no existe o es de otro propietario
SHALL dar `404` con `code` `PRACTICE_TEST_NOT_FOUND`, también al responder o abandonar.

#### Scenario: Continuar donde lo dejé
- **WHEN** se pide un repaso con 7 de 20 respondidas y la pregunta 8 fallada escribiendo
- **THEN** la respuesta es `200` con `answered` 7 y la pregunta 8 en `currentQuestion`, en estado `WRITE_FAILED` con lo
  escrito y las opciones

#### Scenario: Repaso de otro propietario
- **WHEN** se pide un repaso de otro propietario
- **THEN** la respuesta es `404` con `code` `PRACTICE_TEST_NOT_FOUND`

### Requirement: Abandonar un repaso
`POST /api/practice/tests/{id}/abandon` SHALL dar por terminado un repaso a medias (`status` `ABANDONED`) y responder
`200` con el repaso. Lo respondido SHALL seguir contando y las entradas sin responder MUST NOT cambiar: siguen para
repasar. Abandonar un repaso ya abandonado SHALL responder `200` sin cambiar nada; uno terminado, `409` con `code`
`PRACTICE_TEST_FINISHED`.

#### Scenario: Abandonar
- **WHEN** se abandona un repaso con 2 de 20 respondidas
- **THEN** la respuesta es `200` con `status` `ABANDONED`, las 2 entradas respondidas conservan su nivel nuevo, las 18
  restantes siguen para repasar como antes y el resumen ya no trae repaso a medias

### Requirement: Entradas editadas o eliminadas
Si se edita la frase original o la corregida de una entrada, su estado de repaso SHALL borrarse: vuelve a contar como
nueva. Editar la explicación, las etiquetas, el tipo o la clase MUST NOT cambiar su estado de repaso.

Si una entrada se edita (frase original o corregida) o se elimina mientras su pregunta está en un repaso a medias sin
respuesta definitiva, esa pregunta SHALL saltarse: deja de contar en `questions` y, si era la actual, pasa a serlo la
siguiente. Si con eso todas las preguntas restantes quedan saltadas, el repaso SHALL terminar (`COMPLETED`) si tenía
alguna respondida y, si no tenía ninguna, SHALL dejar de existir. Las preguntas ya respondidas MUST NOT cambiar.

#### Scenario: Frase editada
- **WHEN** se corrige la frase corregida de una entrada en el nivel 4
- **THEN** la entrada vuelve a contar como nueva en el resumen

#### Scenario: Explicación editada
- **WHEN** se cambia la explicación de una entrada en el nivel 4
- **THEN** sigue en el nivel 4

#### Scenario: Pregunta saltada
- **WHEN** hay un repaso con 7 de 20 respondidas y se elimina la entrada de la pregunta 12
- **THEN** el repaso pasa a tener 19 preguntas, sigue en la 8 y la entrada eliminada no sale

#### Scenario: Pregunta actual saltada
- **WHEN** se edita la frase original de la entrada de la pregunta actual
- **THEN** la pregunta actual pasa a ser la siguiente y responder la saltada da `409` con `code`
  `PRACTICE_QUESTION_UNAVAILABLE`

#### Scenario: Ya respondida
- **WHEN** se elimina la entrada de una pregunta ya respondida
- **THEN** la pregunta sigue contando como respondida, con su respuesta

### Requirement: Acceso protegido al repaso
Las operaciones del repaso SHALL exigir una sesión iniciada (`401`) y, las que modifican, el token CSRF (`403`). Solo
SHALL leer y modificar repasos y entradas del propietario autenticado.

#### Scenario: Sin sesión
- **WHEN** se pide preparar un repaso sin sesión
- **THEN** la respuesta es `401` con Problem Details

#### Scenario: Entradas de otro propietario
- **WHEN** otro propietario tiene entradas para repasar
- **THEN** ninguna entra en el repaso del propietario autenticado ni sirve de opción en sus huecos
