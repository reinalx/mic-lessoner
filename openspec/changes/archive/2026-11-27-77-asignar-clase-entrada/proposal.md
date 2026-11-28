## Why

La historia [reinalx/mic-lessoner#75](https://github.com/reinalx/mic-lessoner/issues/75) pide indicar a qué clase
corresponde cada entrada, para tener agrupado lo que se trabajó en cada clase aunque se apunte más tarde. Hoy el
backend solo asocia la entrada a la clase en curso al registrarla (`18-entradas-clase-activa`, de
[#18](https://github.com/reinalx/mic-lessoner/issues/18)), y la petición no puede elegir la clase. Esta subtarea,
[reinalx/mic-lessoner#77](https://github.com/reinalx/mic-lessoner/issues/77), permite elegir la clase al registrar una
entrada y cambiarla o quitarla después, y hace cumplir en el servidor la regla de la clase en curso. Publica el contrato
que consume la `[FE]` [reinalx/spa-lessoner#24](https://github.com/reinalx/spa-lessoner/issues/24).

Sigue los criterios de aceptación actualizados de la historia (comentario del diseño en #75) y las decisiones aprobadas
en [#76](https://github.com/reinalx/mic-lessoner/issues/76) (`<!-- design: 76 -->`):

- con una clase en curso, toda entrada nueva va a ella y ninguna entrada puede cambiar de clase hasta que termine;
- sin clase en curso, la entrada nueva va «Sin clase» salvo que se elija otra, y se puede cambiar o quitar la clase de
  cualquier entrada;
- la fecha de una entrada es siempre la de cuando se apunta: no cambia al asignarla a una clase pasada ni se edita.

**Alcance de la issue desactualizado.** El cuerpo de #77 dice «Fecha por defecto = fecha de la sesión pasada elegida».
El diseño aprobado y los criterios actualizados lo contradicen: la entrada conserva la fecha y hora en que se apunta, y
en esa clase aparece «apuntada después». Este change sigue lo decidido; no hay fecha por defecto ni fecha editable.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#24):
  - esquema nuevo `ClassSessionAssignment { id: uuid | null }`: `id` es la clase elegida, o `null` para «sin clase»;
  - `RegisterEntryRequest` (de #28) gana `classSession?: ClassSessionAssignment`. Ausente, el servidor decide como en
    #18 (la clase en curso, o ninguna);
  - `EditEntryRequest` (de #37) gana `classSession?: ClassSessionAssignment`. Ausente, la clase no cambia;
  - `POST /api/entries` y `PATCH /api/entries/{id}` pueden responder `409 CLASS_SESSION_ALREADY_ACTIVE` con la clase en
    curso en `details.activeSession` (código y forma de #15) y `404 CLASS_SESSION_NOT_FOUND` (nuevo) si la clase elegida
    no existe o es de otro propietario.
- **La regla de la clase en curso la hace cumplir el servidor:** con una clase en curso, el alta solo acepta no indicar
  clase o indicar esa misma, y la edición rechaza cualquier cambio de clase. Se valida con el estado real, bajo el
  bloqueo por propietario de #15, no con lo que la SPA tenga en caché.
- La clase elegida al registrar entra en la huella de idempotencia del alta, solo cuando se indica, así que las huellas
  de las altas anteriores no cambian. Un reintento con la misma clave devuelve la entrada original aunque entretanto
  haya empezado o terminado una clase.
- `occurredAt` sigue siendo siempre el momento del registro; mover una entrada de clase cambia solo `updatedAt`.
- Sin migración: la columna `entry.class_session_id` ya la crea #18.

## Capabilities

### New Capabilities
<!-- Ninguna. -->

### Modified Capabilities
- `entries`: elegir la clase al registrar una entrada, cambiarla o quitarla al editarla, y la regla de la clase en curso.
  Modifica el requisito «Entradas registradas durante una clase en curso» de `18-entradas-clase-activa`, que impedía a la
  petición indicar la clase, y añade requisitos nuevos. La capacidad llega con changes aún sin archivar (#28, #37 y #18),
  así que este se archiva después de ellos.

## Impact

- **API**: `apis/openapi/lessoner/v1/components/entries/components.yml` (`ClassSessionAssignment` y el campo
  `classSession` en `RegisterEntryRequest` y `EditEntryRequest`), y las respuestas `404` y `409` de
  `v1/services/entries/entries.yml` y `entries-detail.yml`. `Entry` no cambia: ya lleva `classSessionId` (#18).
  Nuevo `ErrorCode`: `CLASS_SESSION_NOT_FOUND(404)`.
- **Módulos**: `domain` (`ClassSessionRequest`, la regla de la clase en curso, `Entry.register`, `EntryEdit` y
  `Entry.edit`, la huella del alta), `application` (`RegisterEntryHandler` y `EditEntryHandler`), `api-rest`
  (`EntryRestMapper`) y `boot` (tests de integración). `infrastructure` solo escribe la columna que ya existe en la
  actualización de #37.
- **Base de datos**: sin cambios de esquema.
- **Dependencias entre PRs**: necesita `28-registro-rapido` (alta e idempotencia), `37-editar-entrada` (`PATCH`),
  `15-iniciar-sesion-clase` (`ClassSession`, `lockOwner`, `findActive`, `findById`, `CLASS_SESSION_ALREADY_ACTIVE`) y
  `18-entradas-clase-activa` (`Entry.classSessionId`). Se apila sobre la rama que tenga las cuatro.
- **SPA**: [reinalx/spa-lessoner#24](https://github.com/reinalx/spa-lessoner/issues/24) consume este contrato tal cual.
  El listado de clases para el selector es `GET /api/class-sessions` de
  [#24](https://github.com/reinalx/mic-lessoner/issues/24): este change no lo toca.

## Fuera de alcance

- Marcar una entrada como «apuntada después»: lo calcula la SPA comparando `occurredAt` con el `endedAt` de la clase,
  que ya están en el contrato (ver design.md §6). El backend no añade campos para ello.
- Elegir o editar la fecha de una entrada: no se hace nunca (decisión de #12 y de #76).
- El listado paginado de clases que usa el selector: [#22](https://github.com/reinalx/mic-lessoner/issues/22)
  ([#24](https://github.com/reinalx/mic-lessoner/issues/24), change `24-listado-clases`), que solo trae clases
  finalizadas y cuya página siguiente es «Ver clases anteriores».
- `GET /api/class-sessions/{id}`: la SPA saca el título de la clase de una entrada de su caché o del resumen de #21,
  que ya trae `session` (design.md de reinalx/spa-lessoner#24, §4).
- Mover varias entradas a la vez o borrar clases.
- El resto del formulario de alta y edición (tipo, etiquetas): #29, #45.
