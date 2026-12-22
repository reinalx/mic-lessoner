## Why

La historia [reinalx/mic-lessoner#146](https://github.com/reinalx/mic-lessoner/issues/146) «Ver qué errores tengo
para repasar» (épica [#143](https://github.com/reinalx/mic-lessoner/issues/143), fase 1: repaso a petición, sin IA)
abre el apartado «Tests»: al entrar se ve cuántas entradas hay para repasar hoy, cuántas son nuevas y cuántas están
dominadas, si toca repasar, si hay un repaso a medias y, si no hay nada, cuándo es el siguiente. El backend no sabe
nada de repasos todavía. Esta subtarea, [reinalx/mic-lessoner#148](https://github.com/reinalx/mic-lessoner/issues/148),
crea el módulo `practice` con el estado de repaso de cada entrada, la consulta del resumen y su contrato, que consume
la `[FE]` [reinalx/spa-lessoner#96](https://github.com/reinalx/spa-lessoner/issues/96).

Sigue la propuesta funcional acordada en #146 (último comentario `<!-- functional-brief: 146 -->`, v2), sus criterios
de aceptación y el diseño aprobado en [#147](https://github.com/reinalx/mic-lessoner/issues/147)
(`<!-- design: 147 -->`):

- *para repasar* = las nuevas más las practicadas a las que les toca hoy o están atrasadas; *nuevas* = nunca
  practicadas; *dominadas* = superaron el nivel 5;
- entran todas las entradas (errores y mejoras, completas o pendientes); las eliminadas no;
- plazos: 1, 3, 7, 14 o 30 días desde el último repaso según el nivel; dominadas, 60 días; lo atrasado no se pierde;
- «hoy» es el día según el dispositivo;
- *toca repasar* = 2 clases terminadas desde la última respuesta en un repaso (o desde la primera entrada, si nunca se
  ha repasado), hay algo para repasar y no hay ninguna clase en curso;
- repaso a medias: solo hace falta saber si existe y cuántas preguntas lleva respondidas de cuántas;
- al día: cuándo es el siguiente repaso y cuántas entradas tocan ese día.

Es la base de la #149 (hacer el test, subtarea [#151](https://github.com/reinalx/mic-lessoner/issues/151)): el
modelo de nivel, los plazos y el repaso en curso que se definen aquí son los que esa subtarea escribirá.

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#96):
  - tag nuevo `practice` y `GET /api/practice/summary?timeZone=<zona IANA>` (`operationId: getPracticeSummary`);
  - respuesta `PracticeSummary`: entradas en total, para repasar, nuevas, para recordar y dominadas; clases terminadas
    desde el último repaso y si toca repasar (`reminder`); el siguiente repaso (`nextReview`: día y cuántas, solo si
    no hay nada para hoy y hay entradas) y el repaso a medias (`inProgressTest`: id, respondidas y preguntas, o
    `null`);
  - `400` (`VALIDATION_ERROR` con el campo `timeZone`) y `401`, como Métricas.
- Dominio `practice` (nuevo, separado de `entry`): `ReviewLevel` (1–5 con sus plazos), `MemoryState` (nivel, dominada,
  último repaso y próximo repaso, con el plazo de 60 días de las dominadas) y `ReviewItem` (uno por entrada, con el
  `EntryId` como identidad); `PracticeSummary.of(...)` con las reglas de «toca repasar» y del siguiente repaso.
- Persistencia: tablas `review_item` (estado de repaso de una entrada; sin fila = nueva) y `practice_test` (lo mínimo
  de un repaso que lee el resumen: preguntas, respondidas, última respuesta y fin), con sus migraciones Flyway. Nadie
  escribe en ellas todavía: las rellenará la #151.
- Caso de uso `GetPracticeSummary` (query CQRS) y su controlador `PracticeController`.

Fuera de alcance:
- Preparar, responder, abandonar o terminar un repaso, subir o bajar de nivel, los ejercicios y el reinicio de una
  entrada al editar sus frases (#149, subtarea #151). Las columnas de `practice_test` y `review_item` que solo
  necesite el repaso (preguntas, respuestas, fallos seguidos…) las añade esa subtarea.
- El resultado de un repaso (#152) y el historial, las dominadas y las que se resisten (#155).
- Tests periódicos y su configuración (fase 2) y notificaciones del móvil.
- La pantalla, la navegación y el punto de aviso (reinalx/spa-lessoner#96).

## Capabilities

### New Capabilities
- `practice`: resumen de lo que hay para repasar (para repasar, nuevas, para recordar, dominadas), plazos por nivel,
  aviso de que toca repasar, repaso a medias y siguiente repaso, siempre del propietario autenticado.

### Modified Capabilities
<!-- Ninguna: no cambia el comportamiento de entradas, clases ni métricas. -->

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` (tag `practice` y path), `v1/services/practice/practice-summary.yml` y
  `v1/components/practice/components.yml`.
- `domain`: paquete nuevo `practice`.
- `application`: `ports/input/queries/getpracticesummary/` y puerto de salida `ports/output/practice/PracticeRepository`;
  `ClassSessionRepository` gana `countFinishedEndedAfter`.
- `infrastructure/lessoner-postgresql`: `ReviewItemDb`, `PracticeTestDb`, `PracticePostgresqlAdapter`, dos
  migraciones y una consulta más en `ClassSessionPostgresqlAdapter`.
- `api-rest`: `PracticeController` (implementa `PracticeApi` generada) y `PracticeRestMapper`.
- `boot`: `PracticeSummaryIT` y `PracticeRepositoryIT`.
- SPA: nuevo contrato que sincronizar con `npm run api:sync` en reinalx/spa-lessoner#96.
