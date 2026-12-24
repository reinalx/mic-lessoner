## Context

Ver proposal.md (Why) y specs/practice/spec.md. Lo que ya existe y condiciona el diseño (leído en `origin/main`,
693068e, más el change `148-resumen-repaso` de la #148, aún sin implementar, sobre el que se apila esta subtarea):

- `Entry` (dominio `entry`): `type` (`ERROR`/`IMPROVEMENT`), `originalText` y `correctedText` (`EntryText`, hasta 500
  caracteres), `explanation?`, `tagIds`, `occurredAt`, `createdAt`. Las eliminadas llevan `deleted_at` y `EntryDb` las
  oculta (`@SQLRestriction`); `purgeDeletedExcept` borra de verdad las anteriores a la última. Nada impide que la
  original y la corregida sean iguales.
- `EditEntryHandler` aplica un `EntryEdit` y solo actualiza si cambia algo; `DeleteEntryHandler` bloquea al propietario
  (`ClassSessionRepository.lockOwner`, `pg_advisory_xact_lock`) y marca la entrada eliminada.
- Métricas: `MetricsRepository.countErrorsByTag(owner, start, end)` cuenta entradas de tipo error por etiqueta viva
  (`TagErrorCounts`) y `Tag.BY_NAME` ordena por nombre.
- `regionZone(timeZone)` (`api-rest/parameters/RegionZone.kt`) valida la zona y da `400 VALIDATION_ERROR` con el campo.
- `FunctionalException(ErrorCode)` → Problem Details con `code` en `GlobalExceptionHandler`. Los handlers reciben
  `Clock` y `CurrentOwner`. Precedente de `200`/`201` en el mismo `POST`: `POST /entries` con clave repetida.
- Del change `148-resumen-repaso`: módulo `domain/practice` con `ReviewLevel` (plazos 1/3/7/14/30), `MemoryState(level,
  mastered, reviewedAt, dueAt)` con `reviewed(...)` e `isDue(endOfToday)`, `ReviewItem(entryId, ownerId, memory)`,
  `PracticeTestId`, `PracticeTestProgress`; tablas `review_item` (`ON DELETE CASCADE` desde `entry`) y `practice_test`
  (`questions`, `answered`, `last_answered_at`, `ended_at`, índice único de repaso a medias por propietario);
  `PracticeRepository` con `countReviews`, `findTestInProgress`, `lastAnsweredAt`…; `PracticeController` con
  `getPracticeSummary`. Esa propuesta deja a esta subtarea las columnas del repaso y mantener `answered` y
  `last_answered_at`.

## Goals / Non-Goals

**Goals:**
- Un contrato pequeño que deje a la SPA pintar cada pregunta y su corrección sin conocer las reglas (tipos de ejercicio,
  tolerancias, niveles): todo se decide en el servidor.
- Las reglas del repaso en el dominio, puras y con tests, sin IA ni puertos de salida para generar ejercicios.
- Respuestas idempotentes, para que «Reintentar» tras un corte no cuente dos veces.
- Guardar lo que necesitan la #152 (resultado), la #155 (historial y las que se resisten) y las fases 2 y 3: cada
  pregunta con su ejercicio, su respuesta y el nivel antes y después.

**Non-Goals:**
- La consulta del resultado de un repaso (#152): `GET /practice/tests/{id}` solo da progreso y pregunta actual.
- Exponer niveles o fallos de las entradas en la API.
- Optimizar más allá del volumen de un único usuario.

## Decisions

### 1. Contrato

Cuatro paths en el tag `practice` (`PracticeApi`), todos con `sessionCookie` y, los `POST`, con `csrfHeader`:

| Método y path | `operationId` | Respuestas |
|---|---|---|
| `POST /practice/tests` | `startPracticeTest` | `201`/`200` `PracticeTest`, `400`, `401`, `403`, `409` (`NOTHING_TO_PRACTICE`), `500` |
| `GET /practice/tests/{id}` | `getPracticeTest` | `200` `PracticeTest`, `401`, `404` (`PRACTICE_TEST_NOT_FOUND`), `500` |
| `POST /practice/tests/{id}/questions/{questionId}/answers` | `answerPracticeQuestion` | `200` `PracticeAnswerResult`, `400` (`VALIDATION_ERROR`, `INVALID_PRACTICE_ANSWER`), `401`, `403`, `404` (`PRACTICE_TEST_NOT_FOUND`, `PRACTICE_QUESTION_NOT_FOUND`), `409` (`PRACTICE_TEST_FINISHED`, `PRACTICE_QUESTION_UNAVAILABLE`), `500` |
| `POST /practice/tests/{id}/abandon` | `abandonPracticeTest` | `200` `PracticeTest`, `401`, `403`, `404`, `409` (`PRACTICE_TEST_FINISHED`), `500` |

```yaml
StartPracticeTestRequest:            # required: [timeZone]
  timeZone: string, maxLength 64     # zona IANA de región, como en /practice/summary

PracticeTest:                        # todos required
  id:              uuid
  status:          IN_PROGRESS | COMPLETED | ABANDONED
  startedAt:       date-time
  questions:       int32 1..20       # preguntas que cuentan (sin las saltadas)
  answered:        int32 ≥ 0
  currentQuestion: PracticeQuestion | null   # null si no está IN_PROGRESS

PracticeQuestion:                    # todos required
  id:             uuid
  number:         int32 ≥ 1          # «3 de 20»: posición entre las que cuentan
  entryType:      EntryType          # $ref a entries/components.yml
  state:          PENDING | WRITE_FAILED
  writtenAttempt: string[] | null    # lo escrito, en WRITE_FAILED
  exercise:       PracticeExercise

PracticeExercise:                    # todos required
  kind:      CHOOSE_CORRECT | FILL_GAP
  sentences: string[]                # CHOOSE_CORRECT: las 2 frases en el orden en que se muestran; FILL_GAP: []
  mode:      CHOICE | WRITE | null   # solo FILL_GAP
  parts:     string[]                # FILL_GAP: el texto entre huecos (parts.length = gaps.length + 1); CHOOSE_CORRECT: []
  gaps:      PracticeGap[]           # FILL_GAP: 1 o 2; CHOOSE_CORRECT: []

PracticeGap:                         # required
  options: string[] | null           # 2 o 3, en el orden en que se muestran; "" = «(nada)»;
                                     # null en WRITE mientras la pregunta está PENDING

PracticeAnswerRequest:               # required: [step, response, elapsedMs]
  step:      CHOOSE | WRITE | HINT | SOLUTION
  response:  string[] maxItems 2, cada uno maxLength 500
  elapsedMs: int32 0..3600000

PracticeAnswerResult:                # todos required
  questionId: uuid
  outcome:    CORRECT | CORRECT_WITH_HINT | WRONG | RETRY
  response:   string[]
  correction: PracticeCorrection | null      # null en RETRY
  test:       PracticeTest

PracticeCorrection:                  # todos required
  sentence:    string                # la frase corregida completa
  changes:     TextRange[]           # $ref a entries/components.yml: lo cambiado dentro de sentence (puede ir vacío)
  answer:      string[]              # CHOOSE_CORRECT: [frase corregida]; FILL_GAP: la respuesta de cada hueco
  explanation: string | null
```

- Un solo objeto por ejercicio con campos según `kind`, en vez de `oneOf` con discriminador: el generador de Kotlin y
  `openapi-typescript` lo tratan mejor en OpenAPI 3.0.3, y la SPA solo tiene que mirar `kind` y `mode`.
- `parts` en vez de rangos dentro de la frase: la SPA pinta texto, hueco, texto… sin calcular posiciones.
- `PracticeAnswerResult.test` trae el repaso ya actualizado con la pregunta siguiente: tras corregir, la SPA no
  necesita otra petición para avanzar ni para saber si el repaso ha terminado (`status`).
- En `WRITE`, las opciones (la pista) no llegan hasta `RETRY`. No es seguridad (las frases son del propio usuario), sino
  no adelantar la respuesta.
- Los anulables con `$ref` van con `allOf` + `nullable: true`, como el resto del contrato.
- `ErrorCode` gana `PRACTICE_TEST_NOT_FOUND` (404), `PRACTICE_QUESTION_NOT_FOUND` (404), `NOTHING_TO_PRACTICE` (409),
  `PRACTICE_TEST_FINISHED` (409), `PRACTICE_QUESTION_UNAVAILABLE` (409) e `INVALID_PRACTICE_ANSWER` (400). Una pregunta
  saltada y una que no es la actual comparten código: la SPA hace lo mismo en los dos casos (volver a pedir el repaso).

### 2. Un `POST` que prepara o continúa

`startPracticeTest` devuelve el repaso a medias si existe (`200`) y, si no, prepara uno (`201`). «Empezar repaso» y
«Continuar repaso» llevan a la misma pantalla de la SPA, que hace esta llamada sin saber cuál de los dos casos es.

- Concurrencia: el handler toma un bloqueo de propietario propio del repaso (`pg_advisory_xact_lock` con la clave
  `practice:<owner>`, `PracticeRepository.lockOwner`) antes de buscar el repaso a medias; el índice único de la #148 es
  la red de seguridad. Así dos peticiones a la vez devuelven el mismo repaso.
- Alternativa descartada: `GET /practice/tests/current` + `POST` solo para crear. Dos idas y vueltas para lo mismo y la
  misma carrera que resolver.

### 3. Dominio: ejercicios sin IA (`domain/practice/exercise`)

- `SentenceDiff.of(original, corrected)`: tokeniza en palabras (secuencias sin espacios, sin la puntuación de sus
  extremos, que se conserva en el texto pero no cuenta como palabra), compara por LCS sobre las palabras normalizadas
  (minúsculas y apóstrofo único) y devuelve las partes cambiadas: palabras quitadas de la original, palabras puestas en
  la corregida y su rango de caracteres en la corregida. Frases de hasta 500 caracteres: la tabla de LCS es pequeña.
- `Exercise` (sealed): `ChooseCorrect(sentences, correctIndex)` y `FillGap(parts, gaps, mode)`, con `Gap(answer,
  said, options)`. `ExerciseFactory.create(entry, distractorSources, mode, random)` aplica la regla de la spec («Tipo de
  ejercicio»): 1 o 2 partes, ninguna solo quitada, lo cambiado ≤ mitad de las palabras de cada frase → `FillGap`; si no,
  `ChooseCorrect` con las dos frases barajadas. `said` es lo quitado de la original en esa parte (`""` si no había nada).
- Opciones del hueco: `answer`, `said` y, si hay, un fragmento erróneo de otra entrada con etiqueta en común: la parte
  quitada de su primera parte cambiada que tenga palabras quitadas, distinta (sin mayúsculas) de las otras dos; si hay
  varias, una al azar; con dos huecos, distinta para cada uno si se puede. Barajadas con el `Random` recibido.
- `GapMode.of(memory?, inTopErrorTags)`: `CHOICE` si se está recuperando (`writingFailureStreak ≥ 2` y
  `recoveryHits < 2`); `WRITE` si nivel ≥ 3 o dominada, o nivel 2 con etiqueta entre las 3 con más errores; `CHOICE` si
  no (nueva = nivel 1).
- `AnswerMatcher.matches(written, expected)`: normaliza (minúsculas, espacios, puntuación final, apóstrofos) y expande
  contracciones a sus formas largas; `'s` y `'d` dan dos variantes cada una y basta con que alguna coincida (frases
  cortas: pocas combinaciones).
- `random` es un `kotlin.random.Random` inyectado (bean en `boot/config`), para que los tests usen una semilla fija.
- Alternativa descartada: un puerto «generador de ejercicios». No hay nada externo que abstraer en la fase 1; la IA de
  la fase 3 se sumará como otro origen de ejercicios con su procedencia, no como sustituto (decisión de la épica).

### 4. Dominio: selección (`domain/practice/selection`)

`PracticeSelection.of(candidates, topTags, tagErrors, today, zone)` → lista ordenada de hasta 20 (`MAX_QUESTIONS`):

- `PracticeCandidate(entry: Entry, review: ReviewItem?)`; sin `review` es nueva. Excluye las de frases idénticas.
- Practicadas: días de espera = días entre `dueAt` (en la zona) y hoy, descendente; después `lapses` descendente;
  después `dueAt` ascendente.
- Nuevas: errores de su etiqueta con más errores en los últimos 30 días, descendente; después `createdAt` ascendente.
- `TopErrorTags.of(counts, tags)`: las 3 etiquetas vivas con más errores (desempate por `Tag.BY_NAME`), sobre
  `countErrorsByTag(owner, now − 30 días, now)`. El mismo recuento ordena las nuevas.
- El orden de las preguntas es el de la selección: así se cumple lo que dice la pantalla de «Preparando» («primero, lo
  que lleva más tiempo esperando…»).

### 5. Dominio: niveles (`MemoryState`)

`MemoryState` (de la #148) gana `lapses`, `writingFailureStreak` y `recoveryHits`, y la transición
`answered(grade, mode, at)`, con `Grade` = `CORRECT | CORRECT_WITH_HINT | WRONG`:

- `CORRECT`: nivel + 1; en el 5, `mastered = true`. `CORRECT_WITH_HINT`: nivel y `mastered` sin cambios. `WRONG`:
  nivel 1, `mastered = false`, `lapses + 1`. Después, `reviewed(level, mastered, at)` calcula `dueAt` con los plazos de la #148.
- `mode WRITE`: `CORRECT` pone `writingFailureStreak = 0`; `CORRECT_WITH_HINT` y `WRONG` lo suben en 1.
- Con opciones mientras se recupera: cada acierto suma `recoveryHits`; al llegar a 2, los dos contadores vuelven a 0.
- `MemoryState.NEW` (nivel 1, sin contadores) para la primera respuesta de una entrada nueva; el `ReviewItem` se crea
  entonces (creación perezosa, como preveía la #148).

### 6. Agregado `PracticeTest`

`PracticeTest(id, ownerId, startedAt, questions: List<Question>, outcome?, endedAt?)` con `Question` como entidad local
(se responde por id):

- `Question(id, position, entryId, snapshot, exercise, levelBefore, state, writtenAttempt?, answer?)`:
  `snapshot` = tipo, frase original, corregida y explicación de la entrada al preparar (el historial no cambia al
  editarla); `state` = `PENDING | WRITE_FAILED | ANSWERED | SKIPPED`; `Answer(response, grade, hintUsed, elapsed,
  answeredAt, levelBefore, levelAfter)` (niveles como `MemoryState` resumido: nivel y dominada).
- `PracticeTest.prepare(ownerId, selected, now)`; `answer(questionId, step, response, elapsed, memory, now)` →
  `AnswerOutcome` (resultado, grade y el `MemoryState` nuevo si es definitiva) con todas las reglas de «Responder una
  pregunta», «Se responde en orden», «Reintentar» y «Terminar»; `abandon(now)`; `skip(entryId)`.
- `questions`/`answered` derivados de las preguntas (no `SKIPPED`), y `lastAnsweredAt` = la última `answeredAt`; el
  adaptador los escribe en las columnas que lee el resumen de la #148.
- `skip` deja `SKIPPED` la pregunta de esa entrada si no tiene respuesta definitiva; si ya no queda ninguna pendiente,
  termina el repaso (`COMPLETED`) o, sin respondidas, lo marca para borrar (`isEmpty`).

### 7. Responder: dos agregados en una transacción

`AnswerPracticeQuestionHandler` (`@Transactional`): `findForUpdate(owner, testId)` (`SELECT … FOR UPDATE`, serializa
dobles toques y reintentos) → `findReviewItem(owner, entryId)` → `test.answer(...)` → guarda el repaso y, si la
respuesta es definitiva y nueva, el `ReviewItem`. Actualizar dos agregados en una transacción es una concesión
consciente frente a «un agregado por transacción»: «lo que respondo cuenta al momento» exige que la respuesta y el nivel
no puedan quedar descuadrados, y no hay mensajería con la que hacerlo eventual. Se registra con `record_decision` al
implementarlo.

### 8. Editar y eliminar entradas

- `EditEntryHandler`: si cambian `originalText` o `correctedText`, `practiceRepository.deleteReviewItem(owner, entryId)`
  y `skipInProgress(owner, entryId)`.
- `DeleteEntryHandler`: `skipInProgress(owner, entryId)`; el `review_item` se conserva (si se deshace la eliminación,
  vuelve con su nivel; al purgarla, cae en cascada, como en la #148).
- `skipInProgress`: busca el repaso a medias con bloqueo, aplica `skip` y lo guarda (o lo borra si `isEmpty`). Va en la
  misma transacción que la edición.
- Alternativa descartada: saltar al leer (comparando la copia con la entrada). Una lectura escribiría o el número de
  preguntas cambiaría según cuándo se mira, y el resumen de la #148 lee `questions` de la tabla.

### 9. Persistencia

Una migración `V<AAAAMMDDHHmm>__practice_tests.sql`, posterior a las de la #148:

```sql
ALTER TABLE practice_test
    ADD COLUMN outcome VARCHAR(16),
    ADD CONSTRAINT ck_practice_test_outcome CHECK (outcome IN ('COMPLETED', 'ABANDONED')),
    ADD CONSTRAINT ck_practice_test_outcome_when_ended CHECK ((outcome IS NULL) = (ended_at IS NULL));

ALTER TABLE review_item
    ADD COLUMN lapses                 INTEGER  NOT NULL DEFAULT 0,
    ADD COLUMN writing_failure_streak SMALLINT NOT NULL DEFAULT 0,
    ADD COLUMN recovery_hits          SMALLINT NOT NULL DEFAULT 0;

CREATE TABLE practice_question (
    id               UUID        PRIMARY KEY,
    test_id          UUID        NOT NULL REFERENCES practice_test (id) ON DELETE CASCADE,
    position         SMALLINT    NOT NULL,
    entry_id         UUID        REFERENCES entry (id) ON DELETE SET NULL,
    entry_type       VARCHAR(16) NOT NULL,
    original_text    TEXT        NOT NULL,
    corrected_text   TEXT        NOT NULL,
    explanation      TEXT,
    exercise         JSONB       NOT NULL,
    state            VARCHAR(16) NOT NULL,
    written_attempt  TEXT[],
    response         TEXT[],
    grade            VARCHAR(24),
    hint_used        BOOLEAN,
    elapsed_ms       INTEGER,
    answered_at      TIMESTAMPTZ,
    level_before     SMALLINT,
    mastered_before  BOOLEAN,
    level_after      SMALLINT,
    mastered_after   BOOLEAN,
    CONSTRAINT ux_practice_question_position UNIQUE (test_id, position),
    CONSTRAINT ck_practice_question_state CHECK (state IN ('PENDING', 'WRITE_FAILED', 'ANSWERED', 'SKIPPED')),
    CONSTRAINT ck_practice_question_answered CHECK ((state = 'ANSWERED') = (answered_at IS NOT NULL))
);
CREATE INDEX ix_practice_question_entry ON practice_question (entry_id);
```

- `exercise` en JSONB (`@JdbcTypeCode(SqlTypes.JSON)` sobre un DTO del adaptador, con `kind`): la jerarquía de
  ejercicios crecerá en las fases 2 y 3 sin migrar columnas. Es el primer JSONB del proyecto; Hibernate 6 lo mapea sin
  dependencias nuevas.
- `entry_id` con `ON DELETE SET NULL`: al purgar una entrada eliminada, el historial conserva la copia de sus frases.
- `level_before` nulo = entrada nueva. `mastered_*` junto al nivel porque dominada es nivel 5 + `mastered`.
- `PracticeTestDb` gana `outcome` y la colección `questions` (`@OneToMany`, `cascade = ALL`, `orphanRemoval`, ordenada
  por `position`); un repaso tiene como mucho 20, así que se carga entero.

### 10. Puertos

`PracticeRepository` (de la #148) gana:

- `lockOwner(ownerId)`; `findDueCandidates(ownerId, endOfToday): List<PracticeCandidate>` (entradas vivas sin
  `review_item` o con `due_at < endOfToday`, con sus etiquetas); `findDistractorSources(ownerId, tagIds, excluding):
  List<Entry>` (vivas con alguna de esas etiquetas).
- `findTest(ownerId, id)`, `findTestForUpdate(ownerId, id)`, `findTestInProgressForUpdate(ownerId)`,
  `saveTest(test)`, `deleteTest(id)`.
- `findReviewItem(ownerId, entryId)`, `saveReviewItem(item)`, `deleteReviewItem(ownerId, entryId)`.

`MetricsRepository.countErrorsByTag` y `TagRepository.findAllByIds` se reutilizan tal cual.

### 11. Casos de uso y API

- `commands/startpracticetest`: `StartPracticeTestCommand(zone)` → `StartedPracticeTest(test, created: Boolean)`.
  Pasos: `lockOwner` → repaso a medias (devolverlo) → `endOfToday` (como la #148) → candidatos (si no hay,
  `NOTHING_TO_PRACTICE`) → errores por etiqueta de los últimos 30 días y top 3 → `PracticeSelection` → fuentes de
  distractores → `ExerciseFactory` por entrada → `PracticeTest.prepare` → `saveTest`.
- `commands/answerpracticequestion`: decisión 7. Devuelve el `AnswerOutcome` y el repaso.
- `commands/abandonpracticetest`, `queries/getpracticetest` (`readOnly`).
- `PracticeController`: `regionZone` para `timeZone`; `201` o `200` según `created`; `PracticeRestMapper` construye
  `PracticeQuestion` (sin opciones en `WRITE`/`PENDING`) y `PracticeCorrection` (rangos de `changes` desde
  `SentenceDiff`).

## Risks / Trade-offs

- [El diseño (#150) usa ejemplos que no siguen la regla de los criterios: «have went» → «went» con hueco, y «have been
  living» como un solo hueco] → Mandan los criterios de la historia: una palabra que sobraba da «¿Cuál es correcta?» y
  el hueco es solo lo que cambió («have been»). Los textos de las mesas son de ejemplo.
- [La comparación palabra a palabra puede partir mal correcciones con palabras reordenadas] → Salen como varias partes
  o más de la mitad y la pregunta pasa a «¿Cuál es correcta?», que siempre funciona. Marcar el error a mano es de la
  fase 2.
- [Una entrada con la original igual a la corregida cuenta en el resumen pero no entra en el repaso] → Caso degenerado
  (no hay nada que corregir); si es la única, «Empezar repaso» da `NOTHING_TO_PRACTICE`. La SPA lo trata como error de
  preparación.
- [Dos agregados en una transacción] → Decisión 7; si algún día hay eventos de dominio, se separa.
- [`'s` acepta también un posesivo como «is»] → Solo afecta a respuestas escritas en huecos que ya contienen `'s`; es más
  tolerante, no menos.
- [`elapsedMs` lo mide el cliente] → Se valida el rango; es un dato orientativo para la #155, no se muestra.
- [Esta PR va apilada sobre la #148] → Si cambia el esquema de la #148 en revisión, se rebasa y se ajusta la migración.

## Migration Plan

Una migración que añade columnas con valor por defecto y una tabla nueva: sin datos que migrar (la #148 aún no escribe
en sus tablas). Despliegue junto con la #146 y la #149 completas (backend y SPA). Se deshace con una migración que borre
`practice_question` y las columnas nuevas.
