## Context

Ver proposal.md (Why) y specs/practice/spec.md. Lo que condiciona el diseño (código leído en `origin/main`, 693068e, más
los changes `148-resumen-repaso` y `151-repasar-con-test`, aún sin implementar, sobre los que se apila esta subtarea):

- La #151 define el agregado `PracticeTest(id, ownerId, startedAt, questions, outcome?, endedAt?)` con `Question(id,
  position, entryId, snapshot, exercise, levelBefore, state, writtenAttempt?, answer?)` y `Answer(response, grade,
  hintUsed, elapsed, answeredAt, levelBefore, levelAfter)`; `PracticeRepository.findTest(ownerId, id)`; `SentenceDiff` y
  `PracticeCorrection.changes` calculado con él.
- Las consultas siguen `queries/<caso>` con `@Transactional(readOnly = true)`, `CurrentOwner` y
  `FunctionalException(ErrorCode.…)` si no existe (`GetEntryHandler`). Lo que combina dominio con datos de lectura va en
  `application/readmodels`.
- `EntryDb` oculta las eliminadas con `@SQLRestriction`; `purgeDeletedExcept` borra de verdad las que ya no se pueden
  recuperar. En `practice_question`, `entry_id` pasa entonces a nulo (`ON DELETE SET NULL`, #151).

### ¿Basta lo que guarda la #151?

Sí: no hacen falta columnas ni tablas nuevas.

| Lo que pide el resultado | De dónde sale (`practice_question`, `practice_test`) |
|---|---|
| Orden y preguntas saltadas | `position`, `state` |
| Respuesta y tipo de acierto | `response`, `written_attempt`, `grade` |
| Frase correcta y lo cambiado | copia `original_text` y `corrected_text` |
| Tiempo | `elapsed_ms` |
| Dominadas y vuelven a empezar | `level_before`, `mastered_before`, `level_after`, `mastered_after` |
| Completo o incompleto, y cuándo | `outcome`, `ended_at` |

Dos puntos que la #151 no dice expresamente y que esta subtarea fija con tests (decisión 4): que `written_attempt` se
conserva al responder con `SOLUTION`, y que un repaso se puede leer con `entry_id` nulo.

## Goals / Non-Goals

**Goals:**
- Que la SPA pinte el resultado sin aplicar ninguna regla: porcentaje, perfecto, dominadas y vuelven a empezar salen del
  servidor.
- Un resultado estable en el tiempo, para que la #155 lo abra desde el historial con esta misma consulta.

**Non-Goals:**
- Listar repasos o guardar los totales para el historial (#155).
- Repetir en esta consulta lo que ya da el resumen de la #148.

## Decisions

### 1. Contrato

`GET /practice/tests/{id}/result`, tag `practice`, `operationId: getPracticeTestResult`, con `sessionCookie`. Respuestas:
`200` `PracticeTestResult`, `400` (`id` que no es un UUID), `401`, `404` (`PRACTICE_TEST_NOT_FOUND`,
`PRACTICE_RESULT_NOT_FOUND`) y `500`.

```yaml
PracticeTestResult:                  # todos required
  id:              uuid
  status:          COMPLETED | ABANDONED
  finishedAt:      date-time
  questions:       int32 1..20       # sin las saltadas
  answered:        int32 1..20
  correct:         int32 ≥ 0         # sin pista
  correctWithHint: int32 ≥ 0
  wrong:           int32 ≥ 0
  scorePercentage: int32 0..100      # sobre lo respondido; con pista cuenta como acierto
  perfect:         boolean           # COMPLETED y todo CORRECT
  elapsedMs:       int64 ≥ 0
  answers:         PracticeTestAnswer[]   # respondidas, en el orden del repaso

PracticeTestAnswer:                  # todos required
  questionId: uuid
  entryId:    uuid | null            # null si la entrada se ha eliminado
  entryType:  EntryType              # $ref a entries/components.yml
  grade:      CORRECT | CORRECT_WITH_HINT | WRONG
  response:   string[]               # 1 o 2; "" = «(nada)»
  sentence:   string                 # la frase corregida
  changes:    TextRange[]            # $ref a entries/components.yml; puede ir vacío
  mastered:   boolean                # dominada con esta respuesta
  restarted:  boolean                # bajó al nivel 1 con esta respuesta
```

- Subrecurso `result`, y no más campos en `GET /practice/tests/{id}`: esa consulta la usa la pantalla de pregunta en cada
  carga y no debe llevar las 20 correcciones. El cuerpo de la #154 proponía `/api/practice-tests/{id}`; se cuelga de
  `/practice/tests`, que es la ruta de la #151.
- `mastered` y `restarted` por pregunta, sin listas aparte: la SPA necesita las frases de las dominadas, que ya van en
  `answers`, y contar las que vuelven a empezar es un filtro.
- Un código propio para «no hay resultado» y `404` en los dos casos: la SPA hace lo mismo (volver a Tests), y el recurso
  pedido, el resultado, de verdad no existe. Alternativa descartada: `409`, que sugiere que reintentar puede servir.
- `entryId` anulable en vez de un indicador «eliminada»: sin id no hay enlace que construir.

### 2. Reglas en el dominio

`domain/practice/PracticeTestResult`, creado por `PracticeTest.result()`:

- Falla con `FunctionalException(PRACTICE_RESULT_NOT_FOUND)` si el repaso sigue a medias o no tiene respondidas.
- `scorePercentage = (100.0 * (correct + correctWithHint) / answered).roundToInt()`; `perfect = outcome == COMPLETED &&
  correct == answered`; `elapsed` = suma de las respondidas.
- `AnsweredQuestion(questionId, entryId?, entryType, grade, response, sentence, changes, mastered, restarted)`:
  - `response`: `answer.response`, o `writtenAttempt` si vio la solución (`answer.response` vacío);
  - `changes`: los rangos de `SentenceDiff.of(original, corrected)` sobre la copia;
  - `mastered = levelAfter.mastered && levelBefore?.mastered != true`;
  - `restarted = grade == WRONG && levelBefore != null && (levelBefore.mastered || levelBefore.level > FIRST)`.

Alternativa descartada: guardar los totales al terminar el repaso. Obliga a una migración y a mantenerlos; con 20
preguntas como mucho, calcularlos al leer no cuesta nada. Si el historial de la #155 lo necesita, los añadirá.

### 3. Caso de uso y entradas que siguen existiendo

`queries/getpracticetestresult`: `GetPracticeTestResultQuery(testId)`, `UseCase` y `Handler` (`readOnly`):

1. `practiceRepository.findTest(owner, id)` o `PRACTICE_TEST_NOT_FOUND`.
2. `result = test.result()`.
3. `entryRepository.findExistingIds(owner, ids)`: consulta QueryDSL sobre `EntryDb` (sin eliminadas), filtrada por
   propietario.
4. Devuelve el read model `PracticeTestResultDetail(result, existingEntries: Set<EntryId>)`.

`PracticeRestMapper` pone `entryId` solo si está en `existingEntries`. Alternativa descartada: que el adaptador de repasos
deje `entryId` a nulo al leer. Mezclaría en el agregado un dato que depende de otro y rompería su guardado.

### 4. Lo que se exige a la #151

- `PracticeTest.answer(SOLUTION)` conserva `writtenAttempt`, y el adaptador lo sigue escribiendo en `written_attempt` con
  la pregunta en `ANSWERED`.
- `Question.entryId` admite nulo, para leer un repaso cuya entrada ya se ha borrado de la base de datos.

Si al empezar la #154 el código de la #151 ya lo cumple, solo se añaden los tests; si no, se corrige en esta PR, que va
apilada encima. No hay datos antiguos que arreglar: la #151 aún no se ha publicado.

## Risks / Trade-offs

- [La #148 y la #151 no están implementadas] → Los nombres de clases y métodos son los de sus propuestas; si cambian en
  revisión, se rebasa y se ajusta. El contrato no depende de ellos.
- [Si la #151 se publicara antes sin conservar `written_attempt`, los repasos hechos entretanto no tendrían lo escrito] →
  Se publican juntas la #146, la #149 y la #152. Si no fuera posible, adelantar la tarea 2.1 a la PR de la #151.
- [Las mesas de la #153 muestran siempre tantas «vuelven a empezar» como fallos] → Son datos de ejemplo; manda la
  versión 2 de la propuesta funcional: solo las que bajan.
- [Una entrada fallada que ya estaba en el nivel 1 no cuenta en `restarted`, pero sí suma un fallo en `lapses` (#151)] →
  La #155 («han vuelto al nivel 1 al menos dos veces») tendrá que decidir cuál de las dos cuentas usa.
