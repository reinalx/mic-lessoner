# class-sessions Specification

## Purpose
Agrupar lo que se apunta durante una clase de inglés en una sesión de clase del propietario. Cubre empezar una clase,
consultar la que está en curso, la regla de una sola clase en curso y cambiar el título y la nota de una clase.

## Requirements

### Requirement: Empezar una clase
El sistema SHALL empezar una clase del propietario autenticado cuando recibe `POST /api/class-sessions`, y SHALL
responder `201` con la clase creada y su URI en la cabecera `Location`. El cuerpo puede no traer título ni nota. La
hora de inicio la fija el servidor en el momento de la petición, y la clase empieza sin hora de fin. El título y la
nota se guardan sin los espacios del principio y del final; si quedan vacíos, se guardan como ausentes (`null`).

#### Scenario: Empezar sin rellenar nada
- **WHEN** el propietario envía `POST /api/class-sessions` con el cuerpo `{}` y no tiene ninguna clase en curso
- **THEN** la respuesta es `201` con `id`, `title` `null`, `note` `null`, `startedAt` igual a la hora del servidor y
  `endedAt` `null`
- **AND** la cabecera `Location` apunta a `/api/class-sessions/{id}`

#### Scenario: Empezar con título y nota
- **WHEN** el propietario empieza una clase con `title` `"  Clase con Sarah  "` y `note` `"Passive voice"`
- **THEN** la clase creada tiene `title` `"Clase con Sarah"` y `note` `"Passive voice"`

#### Scenario: Título en blanco
- **WHEN** el propietario empieza una clase con `title` formado solo por espacios
- **THEN** la clase creada tiene `title` `null`

#### Scenario: Título o nota demasiado largos
- **WHEN** se envía un `title` de más de 120 caracteres o una `note` de más de 1000
- **THEN** la respuesta es `400` en Problem Details con `code` `VALIDATION_ERROR` y el campo en `errors`
- **AND** no se crea ninguna clase

### Requirement: Una sola clase en curso por propietario
El sistema SHALL permitir como mucho una clase en curso (sin hora de fin) por propietario. Si se pide empezar una
clase sin `finishActive` o con `finishActive` `false` y ya hay una en curso, SHALL responder `409` en Problem Details
con `code` `CLASS_SESSION_ALREADY_ACTIVE` y la clase en curso en `details.activeSession`, con la misma forma que la
respuesta de una clase. No crea nada. Las peticiones concurrentes MUST NOT dejar dos clases en curso del mismo
propietario.

#### Scenario: Ya hay una clase en curso
- **WHEN** el propietario tiene una clase en curso titulada «Clase con Sarah» y envía `POST /api/class-sessions`
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE`
- **AND** `details.activeSession` trae `id`, `title` «Clase con Sarah», `note`, `startedAt` y `endedAt` `null` de la
  clase en curso
- **AND** sigue habiendo una sola clase en curso

#### Scenario: Dos peticiones a la vez
- **WHEN** el propietario, sin clase en curso, envía dos `POST /api/class-sessions` a la vez
- **THEN** una responde `201` y la otra `409` con `code` `CLASS_SESSION_ALREADY_ACTIVE`
- **AND** el propietario tiene una sola clase en curso

### Requirement: Finalizar la clase en curso y empezar otra
El sistema SHALL, cuando recibe `POST /api/class-sessions` con `finishActive` `true` y el propietario tiene una clase
en curso, fijar la hora de fin de esa clase y empezar la nueva con el título y la nota recibidos, las dos cosas en el
mismo instante y de forma atómica, y SHALL responder `201` con la clase nueva. Si no hay ninguna clase en curso, SHALL
empezar la nueva sin más.

#### Scenario: Finalizarla y empezar otra
- **WHEN** el propietario tiene una clase en curso y envía `POST /api/class-sessions` con `finishActive` `true` y
  `title` «Clase con Tom»
- **THEN** la respuesta es `201` con la clase nueva, titulada «Clase con Tom»
- **AND** la clase anterior tiene como hora de fin la hora de inicio de la nueva
- **AND** la clase nueva es la única en curso

#### Scenario: Sin clase en curso
- **WHEN** el propietario no tiene ninguna clase en curso y envía `POST /api/class-sessions` con `finishActive` `true`
- **THEN** la respuesta es `201` con la clase nueva
- **AND** no se modifica ninguna otra clase

### Requirement: Consultar la clase en curso
El sistema SHALL devolver en `GET /api/class-sessions/active` la clase en curso del propietario autenticado con `200`,
o `204` sin cuerpo si no tiene ninguna. La clase en curso se guarda en el servidor y sigue disponible al recargar la
app o desde otro dispositivo.

#### Scenario: Hay una clase en curso
- **WHEN** el propietario tiene una clase en curso y envía `GET /api/class-sessions/active`
- **THEN** la respuesta es `200` con `id`, `title`, `note`, `startedAt` y `endedAt` `null` de esa clase

#### Scenario: No hay clase en curso
- **WHEN** el propietario no tiene ninguna clase en curso, o todas tienen hora de fin
- **THEN** la respuesta es `204` sin cuerpo

### Requirement: La clase no se cierra sola
El sistema MUST NOT fijar la hora de fin de una clase por el tiempo que lleve en curso. Una clase solo termina cuando
se finaliza expresamente.

#### Scenario: Clase olvidada
- **WHEN** el propietario empezó una clase hace más de 3 horas y no la ha finalizado
- **THEN** `GET /api/class-sessions/active` la sigue devolviendo con `endedAt` `null`

### Requirement: Cambiar el título y la nota de una clase
El sistema SHALL sustituir el título y la nota de una clase del propietario cuando recibe
`PATCH /api/class-sessions/{id}`, esté en curso o finalizada, y SHALL responder `200` con la clase actualizada. El
cuerpo trae el título y la nota que debe tener la clase: un campo ausente, `null` o en blanco la deja sin ese dato. Se
aplican el mismo recorte de espacios y los mismos límites que al empezarla. Las horas de inicio y de fin no cambian.

#### Scenario: Poner título a una clase empezada sin título
- **WHEN** el propietario envía `PATCH /api/class-sessions/{id}` de su clase en curso con `title` «Clase con Sarah» y
  `note` «Deberes: unit 4»
- **THEN** la respuesta es `200` con ese título y esa nota, y el mismo `startedAt` y `endedAt`
- **AND** `GET /api/class-sessions/active` devuelve el título y la nota nuevos

#### Scenario: Quitar el título
- **WHEN** el propietario envía `PATCH /api/class-sessions/{id}` con `title` `null` o en blanco
- **THEN** la clase queda con `title` `null`

#### Scenario: Clase finalizada
- **WHEN** el propietario cambia el título de una clase que ya tiene hora de fin
- **THEN** la respuesta es `200` con el título nuevo y la misma hora de fin

#### Scenario: Clase inexistente
- **WHEN** se envía `PATCH /api/class-sessions/{id}` con un `id` que no existe
- **THEN** la respuesta es `404` en Problem Details con `code` `RESOURCE_NOT_FOUND`

#### Scenario: Título demasiado largo
- **WHEN** se envía un `title` de más de 120 caracteres o una `note` de más de 1000
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y la clase no cambia

### Requirement: Las clases son del propietario
El sistema SHALL guardar cada clase con el propietario autenticado y SHALL filtrar por él toda lectura y escritura.
Las clases de otro propietario MUST NOT verse ni modificarse, ni contar para la regla de una sola clase en curso.

#### Scenario: Clase en curso de otro propietario
- **WHEN** otro propietario tiene una clase en curso y el propietario autenticado no tiene ninguna
- **THEN** `GET /api/class-sessions/active` responde `204`
- **AND** `POST /api/class-sessions` responde `201`

#### Scenario: Cambiar una clase de otro propietario
- **WHEN** el propietario autenticado envía `PATCH /api/class-sessions/{id}` con el `id` de una clase de otro
  propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND` y esa clase no cambia

### Requirement: Acceso protegido a las clases
El sistema SHALL exigir una sesión válida en todas las operaciones de `/api/class-sessions` y un token CSRF válido en
`POST` y `PATCH`, como el resto de la API.

#### Scenario: Sin sesión
- **WHEN** se llama a cualquier operación de `/api/class-sessions` sin sesión
- **THEN** la respuesta es `401` en Problem Details con `code` `UNAUTHENTICATED`

#### Scenario: Sin token CSRF
- **WHEN** se envía `POST /api/class-sessions` o `PATCH /api/class-sessions/{id}` con sesión pero sin token CSRF
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED` y no se crea ni cambia nada

### Requirement: Consultar las entradas de una clase
El sistema SHALL devolver en `GET /api/class-sessions/{id}/entries` todas las entradas de esa clase del propietario
autenticado, esté en curso o finalizada, con `200` y el cuerpo
`{ errorCount, improvementCount, entries }`. `entries` SHALL venir ordenada de la más reciente a la más antigua por
`occurredAt` y, a igualdad, por la fecha de creación, y cada elemento SHALL tener la misma forma que la entrada que
devuelve `POST /api/entries`. Una clase sin entradas SHALL responder `200` con la lista vacía y los dos contadores a
`0`. La respuesta no se pagina.

#### Scenario: Clase en curso con entradas
- **WHEN** el propietario tiene en curso una clase con tres entradas registradas a las 18:06, 18:14 y 18:41, y envía
  `GET /api/class-sessions/{id}/entries` con el `id` de esa clase
- **THEN** la respuesta es `200` con `entries` en el orden 18:41, 18:14, 18:06
- **AND** cada entrada trae `id`, `originalText`, `correctedText`, `explanation`, `pending`, `occurredAt`, `createdAt`,
  `updatedAt` y `classSessionId` igual al `id` de la clase

#### Scenario: Recién empezada
- **WHEN** el propietario consulta las entradas de una clase recién empezada
- **THEN** la respuesta es `200` con `entries` vacía, `errorCount` `0` e `improvementCount` `0`

#### Scenario: Clase finalizada
- **WHEN** el propietario consulta las entradas de una clase suya que ya tiene hora de fin
- **THEN** la respuesta es `200` con las entradas que se registraron durante ella

#### Scenario: Solo las entradas de esa clase
- **WHEN** el propietario tiene entradas sin clase y entradas de otra clase, y consulta las de una clase concreta
- **THEN** `entries` solo trae las entradas asociadas a esa clase

### Requirement: Contadores de errores y mejoras de una clase
La consulta de las entradas de una clase SHALL devolver en `errorCount` el número de sus entradas de tipo `ERROR` y en
`improvementCount` el de las de tipo `IMPROVEMENT`, y los dos SHALL sumar el total de `entries`. Al cambiar el tipo de
una entrada, los dos contadores de su clase SHALL reflejarlo en la siguiente consulta.

#### Scenario: Errores y mejoras
- **WHEN** una clase tiene tres errores y una mejora y se consultan sus entradas
- **THEN** `errorCount` es `3` e `improvementCount` es `1`

#### Scenario: Cambiar el tipo de una entrada
- **WHEN** en esa clase se cambia uno de los errores a `IMPROVEMENT` y se vuelven a consultar sus entradas
- **THEN** `errorCount` es `2` e `improvementCount` es `2`

### Requirement: Las entradas de una clase son del propietario
El sistema SHALL filtrar por el propietario autenticado tanto la clase como sus entradas. Si la clase no existe o es
de otro propietario, SHALL responder `404` en Problem Details con `code` `RESOURCE_NOT_FOUND`, sin distinguir los dos
casos. Si el `id` no es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR`. Sin sesión válida, SHALL
responder `401`, como el resto de la API.

#### Scenario: Clase de otro propietario
- **WHEN** el propietario autenticado envía `GET /api/class-sessions/{id}/entries` con el `id` de una clase de otro
  propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND` y no revela sus entradas

#### Scenario: Clase inexistente
- **WHEN** se consulta con un `id` que no corresponde a ninguna clase
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND`

#### Scenario: Identificador no válido
- **WHEN** se consulta `GET /api/class-sessions/abc/entries`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

#### Scenario: Sin sesión
- **WHEN** se consulta `GET /api/class-sessions/{id}/entries` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`

### Requirement: Finalizar una clase
El sistema SHALL finalizar una clase en curso del propietario autenticado cuando recibe
`POST /api/class-sessions/{id}/finish`, sin cuerpo, y SHALL responder `200` con la clase finalizada, con la misma forma
que la respuesta de una clase. La hora de fin SHALL ser la del servidor en el momento de procesar la petición, también
si la clase lleva muchas horas en curso; el cliente MUST NOT poder indicarla. Una clase sin entradas SHALL poder
finalizarse igual. Tras finalizarla, el propietario SHALL quedar sin clase en curso.

#### Scenario: Finalizar la clase en curso
- **WHEN** el propietario tiene en curso «Clase con Sarah», empezada a las 18:00, y envía
  `POST /api/class-sessions/{id}/finish` a las 19:05
- **THEN** la respuesta es `200` con `id`, `title` «Clase con Sarah», `note`, `startedAt` de las 18:00 y `endedAt` de
  las 19:05
- **AND** `GET /api/class-sessions/active` responde `204`

#### Scenario: Clase que se quedó abierta
- **WHEN** el propietario finaliza a las 18:30 una clase que empezó a las 15:10
- **THEN** la clase queda con `endedAt` de las 18:30

#### Scenario: Clase sin entradas
- **WHEN** el propietario finaliza una clase en la que no ha registrado ninguna entrada
- **THEN** la respuesta es `200` con la clase finalizada

#### Scenario: Empezar otra después
- **WHEN** el propietario finaliza su clase en curso y después envía `POST /api/class-sessions` sin `finishActive`
- **THEN** la respuesta es `201` con la clase nueva

### Requirement: Una clase solo se finaliza una vez
Si la clase ya tiene hora de fin, el sistema SHALL responder `409` en Problem Details con `code`
`CLASS_SESSION_ALREADY_FINISHED` y MUST NOT cambiar su hora de fin.

#### Scenario: Ya finalizada
- **WHEN** el propietario envía `POST /api/class-sessions/{id}/finish` de una clase que terminó a las 19:05
- **THEN** la respuesta es `409` con `code` `CLASS_SESSION_ALREADY_FINISHED`
- **AND** la clase sigue con `endedAt` de las 19:05

#### Scenario: Dos peticiones a la vez
- **WHEN** el propietario envía a la vez dos `POST /api/class-sessions/{id}/finish` de su clase en curso
- **THEN** una responde `200` y la otra `409` con `code` `CLASS_SESSION_ALREADY_FINISHED`

### Requirement: Ninguna entrada queda fuera del horario al finalizar
Finalizar una clase y registrar una entrada a la vez MUST NOT dejar una entrada asociada a esa clase con `occurredAt`
posterior a su hora de fin. Una entrada que se registra después de finalizar SHALL quedar sin clase.

#### Scenario: Finalizar y registrar a la vez
- **WHEN** el propietario finaliza su clase en curso y, a la vez, registra una entrada
- **THEN** la entrada queda en esa clase con `occurredAt` no posterior a su `endedAt`, o sin clase (`classSessionId`
  `null`)

### Requirement: Resumen de una clase
El sistema SHALL devolver en `GET /api/class-sessions/{id}/summary` el resumen de una clase del propietario, esté
finalizada o en curso, con `200` y:
- `session`: la clase, con la misma forma que la respuesta de una clase;
- `durationMinutes`: los minutos entre la hora de inicio y la de fin, contados entre los minutos de reloj que se
  muestran (18:00 → 19:05 son `65`), o `null` mientras la clase está en curso;
- `entryCount`, `errorCount` e `improvementCount`: el número de entradas de la clase y cuántas son errores y mejoras,
  con el mismo criterio que la consulta de las entradas de la clase (mientras las entradas no tengan tipo, toda
  entrada cuenta como error);
- `pendingCount`: cuántas de sus entradas están pendientes de completar, con la misma regla que el campo `pending` de
  cada entrada;
- `topTags`: las etiquetas más repetidas en las entradas de la clase, hasta 3, cada una con `tag` (`id` y
  `name`) y `count`, el número de entradas de la clase que la tienen.

#### Scenario: Resumen de una clase finalizada
- **WHEN** una clase de 18:00 a 19:05 tiene 6 entradas, 2 de ellas pendientes, y el propietario pide su resumen
- **THEN** la respuesta es `200` con la clase, `durationMinutes` `65`, `entryCount` `6`, `errorCount` `6`,
  `improvementCount` `0` y `pendingCount` `2`

#### Scenario: Duración por minutos de reloj
- **WHEN** una clase empezó a las 18:00:40 y terminó a las 19:05:10
- **THEN** `durationMinutes` es `65`

#### Scenario: Clase en curso
- **WHEN** el propietario pide el resumen de su clase en curso
- **THEN** la respuesta es `200` con `session.endedAt` `null` y `durationMinutes` `null`

#### Scenario: Los pendientes siguen a las entradas
- **WHEN** el propietario completa la explicación y las etiquetas de una de las 2 entradas pendientes de la clase y
  vuelve a pedir el resumen
- **THEN** `pendingCount` es `1`

### Requirement: Etiquetas más repetidas de una clase
`topTags` SHALL ordenar las etiquetas por el número de entradas de la clase que las tienen, de más a menos, y a igual
número, por nombre en orden alfabético en español sin distinguir mayúsculas ni tildes, como el listado de etiquetas.
SHALL incluir solo etiquetas no eliminadas que aparezcan en alguna entrada de la clase y como mucho 3. Una etiqueta
eliminada MUST NOT aparecer ni ocupar puesto, aunque la tengan entradas de la clase.

#### Scenario: Tres etiquetas con empate
- **WHEN** en una clase Gramática aparece en 2 entradas y Traducción literal, Preposiciones y Vocabulario en 1 cada una
- **THEN** `topTags` trae Gramática con `count` `2`, Preposiciones con `1` y Traducción literal con `1`, en ese orden

#### Scenario: Menos de tres etiquetas
- **WHEN** las entradas de la clase solo usan Preposiciones
- **THEN** `topTags` trae solo Preposiciones

#### Scenario: Entradas sin etiquetas
- **WHEN** ninguna entrada de la clase tiene etiquetas
- **THEN** `topTags` es una lista vacía

#### Scenario: Etiqueta eliminada
- **WHEN** en una clase Artículos aparece en 3 entradas y Gramática en 1, y el propietario elimina Artículos
- **THEN** `topTags` trae solo Gramática con `count` `1`

### Requirement: Clase sin entradas
Una clase sin entradas SHALL ser válida: su resumen SHALL tener `entryCount`, `errorCount`, `improvementCount` y
`pendingCount` a `0` y `topTags` vacía, de modo que cuente como una clase sin errores.

#### Scenario: Resumen de una clase sin entradas
- **WHEN** el propietario finaliza una clase sin entradas y pide su resumen
- **THEN** la respuesta es `200` con los cuatro contadores a `0` y `topTags` vacía

### Requirement: Finalizar y resumir solo clases propias
El sistema SHALL filtrar por el propietario autenticado al finalizar y al resumir. Si la clase no existe o es de otro
propietario, SHALL responder `404` en Problem Details con `code` `RESOURCE_NOT_FOUND`, sin distinguir los dos casos, y
MUST NOT modificarla. Si el `id` no es un UUID, SHALL responder `400` con `code` `VALIDATION_ERROR`. Sin sesión válida,
SHALL responder `401`, y `POST /api/class-sessions/{id}/finish` sin token CSRF SHALL responder `403` con `code`
`ACCESS_DENIED`, como el resto de la API.

#### Scenario: Finalizar una clase de otro propietario
- **WHEN** el propietario autenticado envía `POST /api/class-sessions/{id}/finish` con el `id` de una clase en curso de
  otro propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND` y esa clase sigue en curso

#### Scenario: Resumen de una clase de otro propietario
- **WHEN** el propietario autenticado pide el resumen de una clase de otro propietario
- **THEN** la respuesta es `404` con `code` `RESOURCE_NOT_FOUND`

#### Scenario: Identificador no válido
- **WHEN** se envía `POST /api/class-sessions/abc/finish` o `GET /api/class-sessions/abc/summary`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

#### Scenario: Sin token CSRF
- **WHEN** se envía `POST /api/class-sessions/{id}/finish` con sesión pero sin token CSRF
- **THEN** la respuesta es `403` con `code` `ACCESS_DENIED` y la clase sigue en curso

#### Scenario: Sin sesión
- **WHEN** se llama a cualquiera de las dos operaciones sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`

### Requirement: Listar las clases finalizadas
El sistema SHALL devolver en `GET /api/class-sessions` las clases finalizadas (con hora de fin) del propietario
autenticado, ordenadas de la más reciente a la más antigua por hora de inicio y, a igual hora, por `id` descendente,
con `200` y el cuerpo `{ items, months, page, size, totalElements, totalPages }`. La clase en curso MUST NOT aparecer.
Cada elemento de `items` SHALL traer:
- `session`: la clase, con la misma forma que la respuesta de una clase;
- `durationMinutes`: los minutos entre la hora de inicio y la de fin, con la misma regla que el resumen de una clase
  (18:00 → 19:05 son `65`);
- `entryCount`, `errorCount`, `improvementCount` y `pendingCount`: con los mismos valores que daría el resumen de esa
  clase (mientras las entradas no tengan tipo, toda entrada cuenta como error).

Los elementos MUST NOT traer las etiquetas de la clase.

#### Scenario: Clases de la más reciente a la más antigua
- **WHEN** el propietario tiene finalizadas las clases del 1, del 8 y del 13 de octubre y pide
  `GET /api/class-sessions?timeZone=Europe/Madrid`
- **THEN** la respuesta es `200` con `items` en el orden 13, 8 y 1 de octubre

#### Scenario: La clase en curso no sale
- **WHEN** el propietario tiene una clase en curso y dos finalizadas y pide el listado
- **THEN** `items` trae solo las dos finalizadas y `totalElements` es `2`

#### Scenario: Contadores de una clase
- **WHEN** una clase finalizada de 18:00 a 19:05 tiene 6 entradas, 2 de ellas pendientes
- **THEN** su elemento trae `durationMinutes` `65`, `entryCount` `6`, `errorCount` `6`, `improvementCount` `0` y
  `pendingCount` `2`

#### Scenario: Los contadores coinciden con el resumen
- **WHEN** se compara cada elemento del listado con `GET /api/class-sessions/{id}/summary` de la misma clase
- **THEN** `session`, `durationMinutes`, `entryCount`, `errorCount`, `improvementCount` y `pendingCount` son iguales

#### Scenario: Clase sin entradas
- **WHEN** una clase finalizada no tiene entradas
- **THEN** su elemento trae `entryCount`, `errorCount`, `improvementCount` y `pendingCount` a `0`

#### Scenario: Sin clases finalizadas
- **WHEN** el propietario no tiene ninguna clase finalizada
- **THEN** la respuesta es `200` con `items` y `months` vacíos, `totalElements` `0` y `totalPages` `0`

### Requirement: Listado por páginas
El listado SHALL admitir los parámetros `page` (número de página, desde `0`, por defecto `0`) y `size` (clases por
página, de `1` a `50`, por defecto `20`), y SHALL responder con `page` y `size` aplicados, `totalElements` (clases
finalizadas del propietario) y `totalPages`. Una página posterior a la última SHALL responder `200` con `items` y
`months` vacíos. Una clase MUST NOT salir en dos páginas mientras no cambien las clases del propietario.

#### Scenario: Primera página
- **WHEN** el propietario tiene 45 clases finalizadas y pide `GET /api/class-sessions?timeZone=Europe/Madrid`
- **THEN** `items` trae las 20 más recientes, con `page` `0`, `size` `20`, `totalElements` `45` y `totalPages` `3`

#### Scenario: Página siguiente
- **WHEN** después pide `page=1`
- **THEN** `items` trae de la 21.ª a la 40.ª más reciente, sin repetir ninguna de la primera página

#### Scenario: Más allá de la última página
- **WHEN** pide `page=3` con 45 clases y `size` `20`
- **THEN** la respuesta es `200` con `items` vacía

### Requirement: Total de clases de cada mes
El listado SHALL recibir en `timeZone` la zona horaria del cliente, como identificador IANA de región (por ejemplo
`Europe/Madrid`), y SHALL devolver en `months` un elemento `{ month, classCount }` por cada mes al que pertenezca
alguna clase de `items`, de más reciente a más antiguo. `month` SHALL ser el año y el mes (`AAAA-MM`) de la hora de
inicio de la clase en esa zona, y `classCount` el total de clases finalizadas del propietario que empiezan en ese mes,
estén o no en la página.

#### Scenario: Meses de cada página
- **WHEN** el propietario tiene 4 clases finalizadas en octubre de 2026 y 20 en noviembre, y pide la primera página de
  20
- **THEN** `months` trae `2026-11` con `classCount` `20`
- **AND** al pedir la segunda página, `months` trae `2026-10` con `classCount` `4`

#### Scenario: Mes con clases en dos páginas
- **WHEN** las clases de octubre de 2026 quedan 3 al final de la primera página y 1 al principio de la segunda
- **THEN** las dos páginas traen `2026-10` con `classCount` `4`

#### Scenario: El mes depende de la zona
- **WHEN** una clase empezó el 31 de octubre de 2026 a las 23:30 UTC y se pide el listado con `timeZone`
  `Europe/Madrid`
- **THEN** la clase cuenta en `2026-11`, porque en Madrid empezó el 1 de noviembre a las 00:30

### Requirement: Parámetros del listado no válidos
El sistema SHALL responder `400` en Problem Details con `code` `VALIDATION_ERROR` y el parámetro en `errors` si falta
`timeZone` o no es una zona IANA de región, si `page` es negativo o no es un número, o si `size` está fuera de `1` a
`50` o no es un número.

#### Scenario: Zona que no existe
- **WHEN** se pide `GET /api/class-sessions?timeZone=Europe/Atlantis`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y `timeZone` en `errors`

#### Scenario: Desfase en lugar de zona
- **WHEN** se pide el listado con `timeZone` `+02:00`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y `timeZone` en `errors`

#### Scenario: Sin zona
- **WHEN** se pide `GET /api/class-sessions` sin `timeZone`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR`

#### Scenario: Página demasiado grande
- **WHEN** se pide el listado con `size=51` o con `page=-1`
- **THEN** la respuesta es `400` con `code` `VALIDATION_ERROR` y el parámetro en `errors`

### Requirement: El listado es del propietario
El listado SHALL incluir solo clases del propietario autenticado, y sus contadores y los totales de cada mes SHALL
contar solo sus entradas y sus clases. Sin sesión válida, SHALL responder `401`, como el resto de la API.

#### Scenario: Clases de otro propietario
- **WHEN** otro propietario tiene clases finalizadas en octubre de 2026 y el propietario autenticado tiene 2
- **THEN** `items` trae solo las 2 del propietario y `months` trae `2026-10` con `classCount` `2`

#### Scenario: Sin sesión
- **WHEN** se pide `GET /api/class-sessions` sin cookie de sesión
- **THEN** la respuesta es `401` con `code` `UNAUTHENTICATED`

### Requirement: Contadores por tipo en el resumen y el listado de clases
El resumen de una clase (`GET /api/class-sessions/{id}/summary`) y cada clase del listado (`GET /api/class-sessions`)
SHALL devolver en `errorCount` e `improvementCount` cuántas de sus entradas son de tipo `ERROR` y cuántas de tipo
`IMPROVEMENT`. `pendingCount` SHALL contar las pendientes de los dos tipos.

#### Scenario: Resumen con mejoras
- **WHEN** una clase finalizada tiene cinco errores y dos mejoras, una de ellas pendiente, y se pide su resumen
- **THEN** `errorCount` es `5`, `improvementCount` es `2` y `pendingCount` cuenta esa mejora

#### Scenario: Listado con mejoras
- **WHEN** se listan las clases y una de ellas tiene una mejora
- **THEN** esa clase trae `improvementCount` `1`
