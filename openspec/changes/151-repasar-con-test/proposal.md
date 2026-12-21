## Why

La historia [reinalx/mic-lessoner#149](https://github.com/reinalx/mic-lessoner/issues/149) «Repasar mis errores con un
test» (épica [#143](https://github.com/reinalx/mic-lessoner/issues/143), fase 1: repaso a petición, sin IA) es la que
convierte el registro de errores en práctica: el estudiante pulsa «Empezar repaso» en Tests y responde hasta 20
preguntas sacadas de sus propias frases, y cada respuesta sube o baja el nivel de la entrada. Esta subtarea,
[reinalx/mic-lessoner#151](https://github.com/reinalx/mic-lessoner/issues/151), hace en el backend todo lo que el repaso
necesita: preparar el test, generar los ejercicios, corregir las respuestas, mover los niveles y abandonar, sobre el
módulo `practice` que crea la [#148](https://github.com/reinalx/mic-lessoner/issues/148) (change `148-resumen-repaso`).
El contrato que publica lo consume la `[FE]` [reinalx/spa-lessoner#97](https://github.com/reinalx/spa-lessoner/issues/97).

Sigue la propuesta funcional acordada (último comentario `<!-- functional-brief: 149 -->` de la historia), sus criterios
de aceptación y el diseño aprobado en [#150](https://github.com/reinalx/mic-lessoner/issues/150) (`<!-- design: 150 -->`).

## What Changes

- Contrato OpenAPI (API-first, primer commit tras el change; desbloquea reinalx/spa-lessoner#97), en el tag `practice`:
  - `POST /api/practice/tests` (`startPracticeTest`): prepara un repaso con hasta 20 entradas para repasar o devuelve el
    que está a medias;
  - `GET /api/practice/tests/{id}` (`getPracticeTest`): progreso y pregunta actual;
  - `POST /api/practice/tests/{id}/questions/{questionId}/answers` (`answerPracticeQuestion`): responder, pedir pista o
    ver la solución, con la corrección al momento;
  - `POST /api/practice/tests/{id}/abandon` (`abandonPracticeTest`).
- Dominio `practice`:
  - selección y orden de las entradas del repaso (las que más esperan y más se fallan; después, las nuevas por sus
    etiquetas con más errores);
  - ejercicios sin IA a partir de la frase original y la corregida: «¿Cuál es correcta?» (o «¿Cuál suena más
    natural?» en una mejora) y «Completa el hueco» con uno o dos huecos, con opciones o escribiendo según el nivel;
  - corrección con tolerancias al escribir (mayúsculas, puntuación final, apóstrofos y contracciones);
  - niveles: acertar sin pista sube, con pista se queda, fallar o ver la solución devuelve al nivel 1; acertar en el
    nivel 5 la domina; dos fallos seguidos escribiendo la devuelven a opciones hasta dos aciertos;
  - agregado `PracticeTest` con sus preguntas, cada una con una copia del ejercicio y su respuesta (acierto, pista,
    tiempo y nivel antes y después).
- Editar la frase original o la corregida de una entrada la reinicia como nueva; editarla o eliminarla durante un repaso
  a medias salta su pregunta si aún no se ha respondido.
- Persistencia: tabla `practice_question` y columnas nuevas en `practice_test` (cómo terminó) y `review_item` (fallos y
  contadores para volver a escribir), sobre el esquema de la #148.

Fuera de alcance:
- La pantalla de resultado de un repaso y su consulta (#152), el historial y las entradas que se resisten (#155).
- Repetir al momento las falladas, el modo difícil siempre, marcar el error a mano (fase 2) y la IA (fase 3).
- El resumen de Tests (`GET /api/practice/summary`, #148): no cambia su contrato.
- La SPA (reinalx/spa-lessoner#97).

Publicación: la #146 y la #149 se publican juntas (sin la #149, «Empezar repaso» no lleva a ningún sitio). La PR de esta
subtarea va apilada sobre la de la #148.

## Capabilities

### New Capabilities
- `practice`: hacer un repaso (preparar, responder con corrección al momento, pista y solución, salir y abandonar), los
  ejercicios que salen de cada entrada y cómo cambia su nivel. La capacidad la abre el change `148-resumen-repaso`; si
  ya está archivado al aplicar este, sus requisitos se añaden a `openspec/specs/practice/spec.md`.

### Modified Capabilities
<!-- Ninguna: editar o eliminar una entrada no cambia su contrato; el efecto en los repasos se especifica en `practice`. -->

## Impact

- `apis/openapi/lessoner/`: `openapi-rest.yml` (paths y esquemas), `v1/services/practice/practice-tests.yml`,
  `practice-tests-detail.yml`, `practice-tests-answers.yml`, `practice-tests-abandon.yml` y
  `v1/components/practice/components.yml`.
- `domain/practice`: selección, ejercicios, corrección, niveles y el agregado `PracticeTest`; `ErrorCode` con los códigos
  del repaso.
- `application`: comandos `startpracticetest`, `answerpracticequestion` y `abandonpracticetest`, la query
  `getpracticetest`, `PracticeRepository` ampliado y `EditEntryHandler` y `DeleteEntryHandler` con el efecto en los
  repasos.
- `infrastructure/lessoner-postgresql`: migración, `PracticeQuestionDb`, cambios en `PracticeTestDb` y `ReviewItemDb`, y
  `PracticePostgresqlAdapter`.
- `api-rest`: `PracticeController` (nuevas operaciones de `PracticeApi`) y su mapper.
- `boot`: bean de `Random` y tests de integración del repaso.
- SPA: contrato nuevo que sincronizar con `npm run api:sync` en reinalx/spa-lessoner#97.
