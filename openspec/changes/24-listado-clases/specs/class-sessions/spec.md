## ADDED Requirements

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
