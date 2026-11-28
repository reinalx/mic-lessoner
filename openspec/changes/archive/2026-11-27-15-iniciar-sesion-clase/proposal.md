## Why

La historia [reinalx/mic-lessoner#13](https://github.com/reinalx/mic-lessoner/issues/13) pide poder empezar una clase
sin rellenar nada, para que lo que se apunte durante ella quede agrupado. Hoy el backend no tiene sesiones de clase.
Esta subtarea, [reinalx/mic-lessoner#15](https://github.com/reinalx/mic-lessoner/issues/15), crea el agregado y la
API que necesitan la `[FE]` [reinalx/spa-lessoner#5](https://github.com/reinalx/spa-lessoner/issues/5) y el resto de
historias de la épica [reinalx/mic-lessoner#12](https://github.com/reinalx/mic-lessoner/issues/12).

Sigue el diseño aprobado en [reinalx/mic-lessoner#14](https://github.com/reinalx/mic-lessoner/issues/14): título y nota
opcionales, que se pueden añadir o cambiar después; una sola clase en curso, y si ya hay una, se ofrece volver a ella o
finalizarla y empezar otra con lo que se acaba de escribir.

## What Changes

- Contrato OpenAPI del recurso `class-sessions` (API-first; es lo primero que se sube y desbloquea la `[FE]`):
  - `POST /api/class-sessions`: empieza una clase con título y nota opcionales. La hora de inicio la pone el servidor.
    Responde `201` con la clase. Si ya hay una en curso, `409` en Problem Details con `code`
    `CLASS_SESSION_ALREADY_ACTIVE` y la clase en curso en `details.activeSession`. Con `finishActive: true`, finaliza
    antes la clase en curso, en el mismo instante, y empieza la nueva («Finalizarla y empezar otra»).
  - `GET /api/class-sessions/active`: devuelve la clase en curso (`200`) o `204` si no hay ninguna.
  - `PATCH /api/class-sessions/{id}`: cambia el título y la nota de una clase, esté en curso o finalizada.
- Agregado `ClassSession` (id, propietario, título, nota, inicio y fin) con la regla de una única clase en curso por
  propietario, garantizada también en la base de datos.
- Migración Flyway de la tabla `class_session`.
- Todo se filtra por el propietario autenticado (`CurrentOwner`, de reinalx/mic-lessoner#11).

## Capabilities

### New Capabilities
- `class-sessions`: empezar una clase, consultar la clase en curso, una sola clase en curso por propietario,
  finalizar la clase en curso para empezar otra y cambiar el título y la nota de una clase.

### Modified Capabilities
<!-- Ninguna: no hay specs previas de sesiones de clase en openspec/specs/. -->

## Impact

- **API**: `apis/openapi/lessoner/` gana el tag `class-sessions` (genera `ClassSessionsApi`), tres operaciones y los
  esquemas `ClassSession`, `StartClassSessionRequest`, `UpdateClassSessionRequest` y
  `ClassSessionAlreadyActiveProblem`.
- **Módulos**: `domain` (agregado, value objects y `ErrorCode`), `application` (dos comandos, una consulta y el puerto
  `ClassSessionRepository`), `infrastructure/lessoner-postgresql` (entidad, mapper, repositorio, adaptador y
  migración), `api-rest` (`ClassSessionsController`) y `boot` (tests de integración).
- **Base de datos**: tabla `class_session` en el esquema `lessoner`, con un índice único parcial que impide dos clases
  en curso del mismo propietario.
- **Dependencias**: se apila sobre la PR de reinalx/mic-lessoner#11 (`feat/11-acceso-sesion`), que aporta
  `CurrentOwner`, la seguridad y el CSRF.
- **SPA**: reinalx/spa-lessoner#5 consume este contrato tal cual.
- **Backlog**: el `PATCH /api/class-sessions/{id}` figuraba en el alcance de reinalx/mic-lessoner#24; pasa a esta
  subtarea y #24 lo reutiliza.

## Fuera de alcance

- Finalizar una clase desde su pantalla (`POST /api/class-sessions/{id}/finish`) y su resumen: reinalx/mic-lessoner#21
  (historia #19). Aquí solo se finaliza la clase en curso como parte de empezar otra.
- Listado y detalle de clases (`GET /api/class-sessions` y `GET /api/class-sessions/{id}`): reinalx/mic-lessoner#24.
- Asociar entradas a la clase y sus contadores de errores y mejoras: reinalx/mic-lessoner#18 y #77.
- Cerrar sola una clase olvidada: no se hace nunca. El aviso «¿Sigues en clase?» es solo de la SPA.
- El nombre por defecto de una clase sin título («Clase del mar 13 oct»): es un texto de la SPA, no se guarda.
