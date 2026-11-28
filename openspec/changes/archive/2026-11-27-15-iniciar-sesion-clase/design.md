## Context

- Esta subtarea se apila sobre la PR de reinalx/mic-lessoner#11 (`feat/11-acceso-sesion`), que deja listos
  `CurrentOwner` (`application/ports/output/owner`), `OwnerId` (`domain/owner`), el bean `Clock`, la seguridad
  (`/api/**` exige sesión; `POST`, `PUT`, `PATCH` y `DELETE` exigen CSRF) y `Problem.details`, que
  `GlobalExceptionHandler` rellena con los `details` de `FunctionalException`. `LoginLockedProblem` es el precedente
  de un error con datos propios en `details`.
- Aún no hay ningún agregado de negocio: este es el primero que guarda y filtra por `ownerId`.
- Generador `kotlin-spring` con `interfaceOnly` y `useTags`: un tag genera una interfaz (`ClassSessionsApi`), los DTO
  llevan el sufijo `DTO` y `date-time` se genera como `OffsetDateTime`.
- Los IT comparten contexto y contenedor de PostgreSQL, y el SQL nativo tiene que llevar el esquema `lessoner`.
- Diseño y decisiones de comportamiento: reinalx/mic-lessoner#14 (comentario `<!-- design: 14 -->`).

## Goals / Non-Goals

**Goals:**
- Publicar primero el contrato `class-sessions`, del que depende reinalx/spa-lessoner#5, ya con la forma que
  reutilizarán #18, #21, #24 y #77 (`ClassSession`).
- Que la regla de una sola clase en curso viva en `domain` y además la garantice la base de datos.
- Que «Finalizarla y empezar otra» sea una sola operación atómica.

**Non-Goals:**
- Finalizar una clase con su propio endpoint o calcular su resumen (#21).
- Contadores de errores y mejoras en `ClassSession`: llegan con la asociación de entradas (#18).
- Búsquedas o listados, y por tanto QueryDSL: aquí solo hay lecturas por clave.

## Decisions

### 1. Contrato de API (`apis/openapi/lessoner/`)

Tag `class-sessions` (genera `ClassSessionsApi`). Un fichero por path en `v1/services/class-sessions/`
(`class-sessions.yml`, `class-sessions-active.yml` y `class-sessions-detail.yml`) y los esquemas en
`v1/components/class-sessions/components.yml`. #24 añadirá `get` a `class-sessions.yml` y a `class-sessions-detail.yml`.

| Operación | `operationId` | Petición | Respuestas |
|---|---|---|---|
| `POST /api/class-sessions` | `startClassSession` | `StartClassSessionRequest` | `201` `ClassSession` + `Location` · `400` (`VALIDATION_ERROR`) · `401` · `403` (`ACCESS_DENIED`, CSRF) · `409` `ClassSessionAlreadyActiveProblem` (`CLASS_SESSION_ALREADY_ACTIVE`) · `500` |
| `GET /api/class-sessions/active` | `getActiveClassSession` | — | `200` `ClassSession` · `204` sin clase en curso · `401` · `500` |
| `PATCH /api/class-sessions/{id}` | `updateClassSession` | `UpdateClassSessionRequest` | `200` `ClassSession` · `400` (`VALIDATION_ERROR`) · `401` · `403` (`ACCESS_DENIED`, CSRF) · `404` (`RESOURCE_NOT_FOUND`) · `500` |

`POST` y `PATCH` declaran `security: [sessionCookie, csrfHeader]`, como acordó reinalx/mic-lessoner#11 para las
operaciones que modifican. `{id}` es `format: uuid`.

```yaml
ClassSession:
  type: object
  required: [id, title, note, startedAt, endedAt]
  properties:
    id: { type: string, format: uuid }
    title:
      type: string
      nullable: true
      maxLength: 120
      description: Null when the class has no title. The SPA then shows a default name; it is not stored.
      example: Clase con Sarah
    note: { type: string, nullable: true, maxLength: 1000, example: Passive voice }
    startedAt: { type: string, format: date-time, description: Set by the server when the class starts }
    endedAt: { type: string, format: date-time, nullable: true, description: Null while the class is in progress }
StartClassSessionRequest:
  type: object
  properties:
    title: { type: string, nullable: true, maxLength: 120 }
    note: { type: string, nullable: true, maxLength: 1000 }
    finishActive:
      type: boolean
      default: false
      description: >
        Finish the class in progress, if any, at the same instant the new one starts. Without it, starting while
        a class is in progress answers 409 CLASS_SESSION_ALREADY_ACTIVE.
UpdateClassSessionRequest:
  type: object
  description: >
    Title and note the class must have. A missing, null or blank field leaves the class without it.
  properties:
    title: { type: string, nullable: true, maxLength: 120 }
    note: { type: string, nullable: true, maxLength: 1000 }
ClassSessionAlreadyActiveProblem:
  allOf:
    - $ref: '../errors/components.yml#/components/schemas/Problem'
    - type: object
      required: [details]
      properties:
        details:
          type: object
          required: [activeSession]
          properties:
            activeSession: { $ref: '#/components/schemas/ClassSession' }
```

- `ClassSession` declara todos sus campos como requeridos (los opcionales, `nullable`): la SPA siempre recibe
  `title`, `note` y `endedAt`, aunque valgan `null`.
- `GET /active` responde `204` sin clase en curso, en vez de `404`: no tener clase es el estado normal y `404` se
  confundiría con una ruta inexistente. Alternativa descartada: `200` con `{ "activeSession": null }`, que añade un
  envoltorio solo para este caso.
- `PATCH` sustituye título y nota a la vez. Alternativa descartada: *JSON Merge Patch* (ausente = sin cambios,
  `null` = borrar). Los DTO generados en Kotlin no distinguen un campo ausente de uno `null`, y la SPA siempre envía
  los dos. Por eso la descripción de `UpdateClassSessionRequest` deja explícita la semántica.
- `201` con `Location: /api/class-sessions/{id}`. El `GET` de ese recurso llega con #24; `PATCH` ya funciona sobre él.
- Nuevo `ErrorCode`: `CLASS_SESSION_ALREADY_ACTIVE(409, "There is already a class session in progress")`. Las clases
  que no existen o son de otro propietario usan el `RESOURCE_NOT_FOUND(404)` que ya existe, sin distinguirlos.

### 2. «Finalizarla y empezar otra»: `finishActive` en el `POST`

El diálogo «Ya tienes una clase en curso» ofrece finalizar la clase en curso y empezar otra con lo escrito. Se resuelve
con `finishActive: true` en el mismo `POST`: en una transacción se fija la hora de fin de la clase en curso y se crea la
nueva, con el mismo instante como fin de una e inicio de la otra.

Alternativas descartadas:
- Que la SPA llame a `POST /api/class-sessions/{id}/finish` (#21) y después a `POST /api/class-sessions`: son dos
  peticiones. Si falla la segunda, el usuario se queda sin clase en curso, y #5 dependería de #21.
- Adelantar aquí el endpoint `/finish` de #21: mete en esta historia el flujo de finalizar, que es de #19.

`finishActive` sin clase en curso no es un error: el usuario quiere tener la nueva y la tiene. Si entre el `409` y el
reintento otra petición ha cambiado la clase en curso (p. ej. desde otro dispositivo), se finaliza la que esté en curso
en ese momento. Con un único usuario es asumible.

### 3. Dominio (`domain/classsession`)

- `ClassSessionId` (UUID; `ClassSessionId.new()` genera uno aleatorio).
- `ClassSessionTitle` y `ClassSessionNote`: `ofOrNull(raw: String?)` recorta los espacios de los extremos y devuelve
  `null` si queda vacío. No admiten más de 120 y 1000 caracteres (`require`): la API ya lo valida antes con Bean
  Validation sobre el texto sin recortar, así que el `require` solo protege el invariante. Cada uno con su
  `DomainGenerator` para Instancio.
- Agregado `ClassSession(id, ownerId, title, note, startedAt, endedAt)`:
  - `isActive`: no tiene hora de fin.
  - `ClassSession.start(ownerId, title, note, now, active: ClassSession?)`: la regla de una sola clase en curso. Si
    `active` no es nula, lanza `FunctionalException(CLASS_SESSION_ALREADY_ACTIVE)` con
    `details = {"activeSession": {id, title, note, startedAt, endedAt}}`, con los mismos nombres y la misma forma que
    `ClassSession` en la API (valores primitivos, `Instant` y `UUID`; los `null` se incluyen). El `ObjectMapper` de
    Boot escribe los `Instant` en ISO-8601, igual que los `OffsetDateTime` de los DTO.
  - `finish(now)`: devuelve la clase con hora de fin (`check(isActive)`). Lo reutilizará #21.
  - `describe(title, note)`: devuelve la clase con el título y la nota nuevos; no toca las horas.

### 4. Casos de uso (`application`)

- `ports/output/classsession/ClassSessionRepository`:
  - `lockOwner(ownerId)`: serializa hasta el final de la transacción los cambios de clases de ese propietario.
  - `findActive(ownerId): ClassSession?`, `findById(ownerId, id): ClassSession?` (filtra siempre por propietario) y
    `save(session)`.
- `ports/input/commands/startclasssession`: `StartClassSessionCommand(title, note, finishActive)`,
  `StartClassSessionUseCase` y `StartClassSessionHandler` (`@Transactional`, `CurrentOwner` y `Clock`):
  1. `lockOwner(ownerId)` y `active = findActive(ownerId)`.
  2. Si hay `active` y `finishActive`, `save(active.finish(now))` y sigue sin clase en curso.
  3. `ClassSession.start(ownerId, title, note, now, active)` (lanza el `409` si sigue habiendo una) y `save`.
  4. Devuelve la clase creada.
- `ports/input/commands/updateclasssession`: `UpdateClassSessionCommand(id, title, note)`, `UpdateClassSessionUseCase`
  y `UpdateClassSessionHandler` (`@Transactional`): `findById(ownerId, id)` o `RESOURCE_NOT_FOUND`, `describe` y `save`.
  Devuelve la clase actualizada.
- `ports/input/queries/getactiveclasssession`: `GetActiveClassSessionQuery`, `GetActiveClassSessionUseCase` y
  `GetActiveClassSessionHandler` (`@Transactional(readOnly = true)`), que devuelve `ClassSession?`.
- Los comandos devuelven el agregado resultante para responder con él sin otra lectura; `api-rest` lo mapea al DTO.

### 5. Persistencia y concurrencia (`infrastructure/lessoner-postgresql`)

Migración `V<AAAAMMDDHHmm>__create_class_session.sql`:

```sql
CREATE TABLE class_session (
    id         UUID          PRIMARY KEY,
    owner_id   UUID          NOT NULL,
    title      VARCHAR(120),
    note       VARCHAR(1000),
    started_at TIMESTAMPTZ   NOT NULL,
    ended_at   TIMESTAMPTZ,
    CONSTRAINT ck_class_session_ended_after_started CHECK (ended_at IS NULL OR ended_at >= started_at)
);

CREATE UNIQUE INDEX ux_class_session_active_owner ON class_session (owner_id) WHERE ended_at IS NULL;
```

- El índice único parcial es la garantía final de una sola clase en curso por propietario y, a la vez, el índice de
  `findActive`. El índice para listar por fecha llegará con #24, que es quien lo necesita.
- `lockOwner` toma un bloqueo consultivo de transacción, `pg_advisory_xact_lock`, con una clave derivada del
  `ownerId` (`hashtextextended(owner_id::text, 0)`), con `JdbcTemplate` en el adaptador. Así dos `POST` simultáneos
  se evalúan de uno en uno y el segundo recibe un `409` con los datos de la clase en curso, en vez de un `500` por
  violar el índice. No hay fila de propietario que bloquear con `SELECT … FOR UPDATE`. Es el mismo enfoque que el
  `lockFor` de los intentos de acceso de #11.
- `ClassSessionDb`, `ClassSessionMapper` (MapStruct, con `ValueObjectMapper` ampliado para `ClassSessionId`,
  `ClassSessionTitle` y `ClassSessionNote`), `ClassSessionJpaRepository` (`findByOwnerIdAndEndedAtIsNull` y
  `findByIdAndOwnerId`) y `ClassSessionPostgresqlAdapter`.

### 6. API REST (`api-rest`)

`ClassSessionsController` implementa `ClassSessionsApi` con `ClassSessionRestMapper` (MapStruct): DTO de petición →
comando (el `id` del path entra en `UpdateClassSessionCommand`) y `ClassSession` → `ClassSessionDTO` (`Instant` →
`OffsetDateTime` en UTC). `startClassSession` responde `201` con `Location` construida desde la petición;
`getActiveClassSession`, `200` o `204`.

## Risks / Trade-offs

- [El `404` no distingue «no existe» de «es de otro propietario»] → Es intencionado: no revela que existe una clase
  ajena.
- [`details.activeSession` se arma a mano en el dominio y podría separarse de `ClassSessionDTO`] → El IT compara la
  `details.activeSession` del `409` con la respuesta de `GET /active` de la misma clase.
- [Bloqueo consultivo con clave de 64 bits a partir de un hash] → Dos propietarios podrían compartir clave y
  esperarse entre sí unos milisegundos. No afecta a la corrección y con un único usuario no ocurre.
- [`finishActive` finaliza la clase que esté en curso al llegar la petición, no necesariamente la que vio el usuario]
  → Ver §2. Con un único usuario es asumible; si molestara, se añadiría el `id` esperado.
- [`Location` apunta a un recurso sin `GET` hasta #24] → `PATCH` ya funciona sobre esa URI y la SPA no la usa.
- [IT con estado compartido] → Los IT de clases vacían `class_session` antes de cada test.

## Migration Plan

1. Flyway crea `class_session` al arrancar. No hay datos que migrar.
2. Marcha atrás: revertir el despliegue. La tabla nueva no afecta a la versión anterior.
