## Why

La historia [reinalx/mic-lessoner#152](https://github.com/reinalx/mic-lessoner/issues/152) «Ver el resultado de un
repaso» (épica [#143](https://github.com/reinalx/mic-lessoner/issues/143), fase 1: repaso a petición, sin IA) cierra el
repaso: al terminarlo o abandonarlo, el estudiante ve cuánto ha acertado, qué ha fallado, qué ha dominado y qué vuelve a
empezar. La [#151](https://github.com/reinalx/mic-lessoner/issues/151) (change `151-repasar-con-test`) guarda cada
respuesta, pero su `GET /api/practice/tests/{id}` solo da el progreso y la pregunta actual. Esta subtarea,
[reinalx/mic-lessoner#154](https://github.com/reinalx/mic-lessoner/issues/154), añade la consulta del resultado, que
consume la `[FE]` [reinalx/spa-lessoner#98](https://github.com/reinalx/spa-lessoner/issues/98).

Sigue la propuesta funcional acordada, versión 2 (último comentario `<!-- functional-brief: 152 -->` de la historia), sus
criterios de aceptación y el diseño aprobado en [#153](https://github.com/reinalx/mic-lessoner/issues/153)
(`<!-- design: 153 -->`).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#98), en el tag `practice`:
  `GET /api/practice/tests/{id}/result` (`getPracticeTestResult`), con el porcentaje, si el repaso es perfecto, cuántas
  bien, con pista y falladas, el tiempo total y cada pregunta respondida en su orden, con la respuesta, la frase correcta
  y si la entrada quedó dominada o volvió a empezar.
- Reglas del resultado en el dominio `practice`:
  - el porcentaje cuenta los aciertos con pista y se calcula sobre lo respondido;
  - perfecto = 100 %, sin pistas y repaso completo;
  - dominada en este repaso = no lo estaba antes de responder y lo está después;
  - vuelve a empezar = fallada que estaba en el nivel 2 o superior, o dominada.
- Un repaso a medias, o abandonado sin responder nada, no tiene resultado: `404` con `PRACTICE_RESULT_NOT_FOUND`.
- El resultado sale de lo guardado en el repaso, no de la entrada actual: no cambia si después la entrada sube o baja de
  nivel, se edita o se elimina. Si la entrada se elimina, su pregunta sigue en el resultado sin `entryId`.
- **Requisito nuevo sobre lo que guarda la #151:** lo escrito en un hueco (`written_attempt`) se conserva después de
  pulsar «Ver solución». Esa respuesta se envía vacía, así que sin él no se podría mostrar «Respondiste …». La propuesta
  de la #151 tiene la columna, pero no dice que se conserve.

Fuera de alcance:
- El historial de repasos, su evolución y las entradas que se resisten (#155).
- «Te quedan N para hoy» y el siguiente repaso: ya los da `GET /api/practice/summary` (#148), que no cambia.
- Los mensajes, la celebración y la pantalla (reinalx/spa-lessoner#98).
- Repetir al momento las falladas (fase 2).

La PR va apilada sobre la de la #151.

## Capabilities

### New Capabilities
- `practice`: ver el resultado de un repaso terminado o abandonado. La capacidad la abre el change `148-resumen-repaso` y
  la amplía `151-repasar-con-test`; si ya están archivados al aplicar este, sus requisitos se añaden a
  `openspec/specs/practice/spec.md`.

### Modified Capabilities
<!-- Ninguna de las que ya están en openspec/specs/. -->

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` (path y esquemas), `v1/services/practice/practice-tests-result.yml` y
  `v1/components/practice/components.yml`.
- `domain/practice`: `PracticeTestResult` y sus reglas; `ErrorCode.PRACTICE_RESULT_NOT_FOUND`.
- `application`: query `getpracticetestresult`, read model `PracticeTestResultDetail` y
  `EntryRepository.findExistingIds`.
- `infrastructure/lessoner-postgresql`: esa consulta en `EntryPostgresqlAdapter`. Sin migraciones.
- `api-rest`: `PracticeController` (operación nueva de `PracticeApi`) y `PracticeRestMapper`.
- `boot`: `PracticeTestResultIT`.
- SPA: contrato nuevo que sincronizar con `npm run api:sync` en reinalx/spa-lessoner#98.
