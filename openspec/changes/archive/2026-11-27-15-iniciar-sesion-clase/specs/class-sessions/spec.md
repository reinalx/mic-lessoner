## Purpose

Agrupar lo que se apunta durante una clase de inglés en una sesión de clase del propietario. Cubre empezar una clase,
consultar la que está en curso, la regla de una sola clase en curso y cambiar el título y la nota de una clase.

## ADDED Requirements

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
