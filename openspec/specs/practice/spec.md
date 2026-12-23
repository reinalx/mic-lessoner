# practice Specification

## Purpose
Que el estudiante sepa en el apartado «Tests» qué tiene para repasar: cuántas entradas le tocan hoy, cuántas son
nuevas y cuántas ha dominado, si le toca repasar, si tiene un repaso a medias y, si está al día, cuándo es el
siguiente repaso.

Que el estudiante repase sus errores y mejoras con un test preparado al momento a partir de sus propias frases: cada
respuesta se corrige y cuenta al instante, y mueve el nivel de la entrada hasta dominarla.

Que el estudiante vea, al terminar o abandonar un repaso y también más tarde, qué ha acertado, qué ha fallado, qué ha
dominado y qué vuelve a empezar, tal como quedó en ese repaso.

Que el estudiante vea en «Tests» cómo va: cuántas entradas tiene en cada nivel y dominadas, qué porcentaje acierta en sus
últimos repasos, cuáles se le resisten y qué repasos ha hecho.

## Requirements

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
