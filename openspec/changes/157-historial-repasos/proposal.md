## Why

La historia [reinalx/mic-lessoner#155](https://github.com/reinalx/mic-lessoner/issues/155) «Ver mi historial de repasos y
lo que he dominado» (épica [#143](https://github.com/reinalx/mic-lessoner/issues/143)) quiere que el estudiante sepa qué ha
conseguido corregir y qué se le resiste. Los datos ya se guardan en cada respuesta
([#151](https://github.com/reinalx/mic-lessoner/issues/151)), pero la API solo da el resumen de hoy y el resultado de un
repaso suelto. Esta subtarea, [reinalx/mic-lessoner#157](https://github.com/reinalx/mic-lessoner/issues/157), añade las
consultas que necesita la `[FE]` [reinalx/spa-lessoner#100](https://github.com/reinalx/spa-lessoner/issues/100).

Sigue la propuesta funcional acordada (comentario `<!-- functional-brief: 155 -->` de la historia), sus criterios de
aceptación y el diseño aprobado en [#156](https://github.com/reinalx/mic-lessoner/issues/156) (`<!-- design: 156 -->`). El
«Alcance» de la #157 es anterior: donde dice «vueltas al nivel 1 al menos dos veces», manda la propuesta funcional
(falladas al menos 2 veces y aún por debajo del nivel 4).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#100), en el tag `practice`:
  - `GET /api/practice/progress`: todo lo que enseña Tests debajo de la tarjeta de repaso, en una petición. Entradas nuevas,
    en cada nivel y dominadas; el resumen de los últimos 10 repasos completos; las 3 que más se resisten y los 3 últimos
    repasos, con sus totales;
  - `GET /api/practice/tests`: los repasos anteriores por páginas, con el total de cada mes y cuántos hay incompletos;
  - `GET /api/practice/entries?filter=STRUGGLING|MASTERED`: las que se resisten o las dominadas, por páginas.
- `GET /api/entries/{id}` gana `review`, el estado de repaso de la entrada: nivel, si está dominada, cuándo le toca y cuántas
  veces se ha acertado y fallado; `null` si es nueva. Es un campo más: lo que ya usa la SPA no cambia.
- El estado de repaso de una entrada guarda también sus aciertos y desde cuándo está dominada. Una migración añade las dos
  columnas y las rellena con las respuestas que ya hay.
- Reglas en el dominio: se resiste = 2 fallos o más y nivel 1 a 3; el porcentaje del resumen se calcula sobre todas las
  preguntas de los últimos 10 repasos completos; los incompletos están en la lista, pero no en el resumen.

Fuera de alcance:
- Rachas, un repaso solo con las que se resisten, cambios en Métricas y filtrar, buscar o borrar repasos anteriores.
- `GET /api/practice/summary` y `GET /api/practice/tests/{id}/result`, que no cambian.
- Las pantallas y los textos (reinalx/spa-lessoner#100).

## Capabilities

### New Capabilities
- `practice`: el progreso, los repasos anteriores y las entradas que se resisten o están dominadas. La capacidad la abre
  `148-resumen-repaso` y la amplían `151-repasar-con-test` y `154-resultado-repaso`; la PR #171, aún abierta, los archiva y
  crea `openspec/specs/practice/spec.md`. Este change solo añade requisitos, así que vale igual antes o después de esa PR.

### Modified Capabilities
- `entries`: consultar una entrada devuelve también su estado de repaso.

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml`, `v1/services/practice/` (`practice-progress.yml` y `practice-entries.yml`
  nuevos; `get` en `practice-tests.yml`), `v1/components/practice/components.yml` y `v1/components/entries/components.yml`.
- `domain/practice`: `MemoryState`, qué entrada se resiste y el cálculo del porcentaje.
- `application`: queries `getpracticeprogress`, `listpracticetests` y `listpracticeentries`, `GetEntryHandler`, sus read
  models y `PracticeRepository`.
- `infrastructure/lessoner-postgresql`: migración sobre `review_item`, `ReviewItemDb`, `PracticeMapper` y
  `PracticePostgresqlAdapter`.
- `api-rest`: `PracticeController`, `PracticeRestMapper` y `EntryRestMapper`.
- `boot`: tests de integración de las tres consultas, del detalle de una entrada y de la migración.
- SPA: contrato nuevo que sincronizar con `npm run api:sync` en reinalx/spa-lessoner#100.
